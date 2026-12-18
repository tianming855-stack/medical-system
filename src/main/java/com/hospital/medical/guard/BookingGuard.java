package com.hospital.medical.guard;

import com.hospital.medical.exception.BizException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import jakarta.annotation.Resource;

/**
 * 挂号链路的“熔断 + 降级”执行器。
 *
 * <p>调用顺序：先问熔断器要许可，拿不到许可直接返回降级提示（这一步不碰数据库）；
 * 拿到许可后执行业务，业务异常（号源已满、重复挂号等）视为“系统健康”，
 * 只有非业务异常（数据库超时、连接池耗尽、空指针等）才计入失败样本。</p>
 *
 * <p>降级语义：熔断打开期间接口返回 503 + 可读文案，同时提供替代入口提示，
 * 保证用户看到的是“稍后再试”，而不是线程被拖死后的长时间等待。</p>
 */
@Component
public class BookingGuard {

    private static final Logger log = LoggerFactory.getLogger(BookingGuard.class);

    @Resource
    private CircuitBreaker circuitBreaker;
    @Resource
    private GuardProperties properties;

    /** 故障注入开关：仅用于演示与测试，打开后所有挂号调用都按数据库异常处理 */
    private volatile boolean faultInjected;

    public <T> T protect(String action, Supplier<T> supplier) {
        if (!circuitBreaker.tryAcquire()) {
            log.warn("熔断打开，{} 请求被直接降级", action);
            throw new BizException(503, properties.getBreaker().getDegradeMessage());
        }
        if (faultInjected) {
            circuitBreaker.recordFailure();
            throw new BizException(503, "数据库连接超时（故障注入演示）");
        }
        try {
            T result = supplier.get();
            circuitBreaker.recordSuccess();
            return result;
        } catch (BizException e) {
            // 号源已满、重复挂号属于正常业务反馈，不影响系统健康度
            circuitBreaker.recordSuccess();
            throw e;
        } catch (RuntimeException e) {
            circuitBreaker.recordFailure();
            log.error("{} 执行失败，计入熔断样本：{}", action, e.getMessage());
            throw e;
        }
    }

    public void setFaultInjected(boolean enabled) {
        this.faultInjected = enabled;
        log.warn("故障注入开关 -> {}", enabled ? "开启" : "关闭");
    }

    public boolean isFaultInjected() {
        return faultInjected;
    }

    public Map<String, Object> status() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("faultInjected", faultInjected);
        map.put("breaker", circuitBreaker.snapshot());
        map.put("rateLimit", Map.of(
                "enabled", properties.getRateLimit().isEnabled(),
                "capacity", properties.getRateLimit().getCapacity(),
                "windowSeconds", properties.getRateLimit().getWindowSeconds()));
        return map;
    }

    public void reset() {
        circuitBreaker.reset();
        faultInjected = false;
    }
}
