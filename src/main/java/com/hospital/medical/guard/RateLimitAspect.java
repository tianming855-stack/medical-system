package com.hospital.medical.guard;

import com.hospital.medical.exception.RateLimitException;
import com.hospital.medical.security.LoginUser;
import com.hospital.medical.security.UserContext;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 限流切面：在进入业务方法之前先扣一次“通行额度”，配额用尽直接返回 429，
 * 不占用数据库连接与业务线程，这正是限流要挡在最前面的原因。
 */
@Aspect
@Component
@Order(2)
public class RateLimitAspect {

    private static final String KEY_PREFIX = "med:rl:";

    @Resource
    private SlidingWindowRateLimiter rateLimiter;
    @Resource
    private GuardProperties properties;

    @Around("@annotation(com.hospital.medical.guard.RateLimit)")
    public Object around(ProceedingJoinPoint point) throws Throwable {
        RateLimit rateLimit = findAnnotation(point);
        if (rateLimit == null) {
            return point.proceed();
        }
        GuardProperties.RateLimit config = properties.getRateLimit();
        if (!config.isEnabled()) {
            return point.proceed();
        }
        int capacity = rateLimit.capacity() > 0 ? rateLimit.capacity() : config.getCapacity();
        int window = rateLimit.windowSeconds() > 0 ? rateLimit.windowSeconds() : config.getWindowSeconds();
        String key = KEY_PREFIX + rateLimit.name() + ":" + identity();
        long[] result = rateLimiter.tryAcquire(key, capacity, window, UUID.randomUUID().toString());
        if (result[0] != 1L) {
            long retryMillis = result[2];
            throw new RateLimitException("请求过于频繁，已触发限流保护",
                    retryMillis, capacity, window);
        }
        return point.proceed();
    }

    /** 从目标方法上读取注解（兼容接口代理） */
    private RateLimit findAnnotation(ProceedingJoinPoint point) {
        org.aspectj.lang.reflect.MethodSignature signature =
                (org.aspectj.lang.reflect.MethodSignature) point.getSignature();
        java.lang.reflect.Method method = signature.getMethod();
        RateLimit annotation = method.getAnnotation(RateLimit.class);
        if (annotation != null) {
            return annotation;
        }
        try {
            return point.getTarget().getClass()
                    .getMethod(method.getName(), method.getParameterTypes())
                    .getAnnotation(RateLimit.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    /** 已登录用户按 userId 限流，未登录（理论上不会出现）退回客户端 IP */
    private String identity() {
        LoginUser user = UserContext.get();
        if (user != null && user.getUserId() != null) {
            return "u" + user.getUserId();
        }
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes != null) {
            HttpServletRequest request = attributes.getRequest();
            return "ip" + request.getRemoteAddr();
        }
        return "anonymous";
    }
}
