package com.hospital.medical.lock;

import com.hospital.medical.exception.BizException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.Ordered;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.core.annotation.Order;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * 分布式锁切面：把 {@link DistributedLock} 标注的方法包进 Redisson 可重入锁。
 *
 * <p>三个关键点：</p>
 * 1. {@code tryLock(wait, lease, unit)} 带超时，抢不到立即失败而不是无限阻塞，避免请求线程堆积；
 * 2. {@code leaseTime} 兜底，持锁进程崩溃后锁会自动释放，不会把号源永久锁死；
 * 3. 释放前用 {@code isHeldByCurrentThread} 判断，防止误删别人的锁；
 *    切面优先级设为最高，保证锁在事务开启前拿到、事务提交后才释放。
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DistributedLockAspect {

    private static final Logger log = LoggerFactory.getLogger(DistributedLockAspect.class);
    private static final String KEY_PREFIX = "med:lock:";
    private static final ParameterNameDiscoverer NAME_DISCOVERER = new DefaultParameterNameDiscoverer();
    private static final ExpressionParser PARSER = new SpelExpressionParser();

    @Resource
    private RedissonClient redissonClient;

    @Around("@annotation(com.hospital.medical.lock.DistributedLock)")
    public Object around(ProceedingJoinPoint point) throws Throwable {
        DistributedLock distributedLock = findAnnotation(point);
        if (distributedLock == null) {
            return point.proceed();
        }
        String key = KEY_PREFIX + resolveKey(point, distributedLock.key());
        RLock lock = redissonClient.getLock(key);
        boolean acquired;
        try {
            acquired = lock.tryLock(distributedLock.waitMillis(), distributedLock.leaseMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(503, "获取号源锁被中断，请重试");
        }
        if (!acquired) {
            log.warn("获取分布式锁失败 key={} wait={}ms", key, distributedLock.waitMillis());
            throw new BizException(429, distributedLock.failMessage());
        }
        try {
            return point.proceed();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /** 从被代理方法上取注解：优先目标类方法（实现类上才有注解），兜底接口方法 */
    private DistributedLock findAnnotation(ProceedingJoinPoint point) {
        MethodSignature signature = (MethodSignature) point.getSignature();
        Method targetMethod = signature.getMethod();
        DistributedLock annotation = targetMethod.getAnnotation(DistributedLock.class);
        if (annotation != null) {
            return annotation;
        }
        try {
            Method implMethod = point.getTarget().getClass()
                    .getMethod(targetMethod.getName(), targetMethod.getParameterTypes());
            return implMethod.getAnnotation(DistributedLock.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    /** 解析 SpEL，得到业务维度的锁键（例如 schedule:1:2026-12-20:1） */
    private String resolveKey(ProceedingJoinPoint point, String expression) {
        MethodSignature signature = (MethodSignature) point.getSignature();
        Method method = signature.getMethod();
        MethodBasedEvaluationContext context = new MethodBasedEvaluationContext(
                point.getTarget(), method, point.getArgs(), NAME_DISCOVERER);
        Object value = PARSER.parseExpression(expression).getValue(context);
        return value == null ? "null" : value.toString();
    }
}
