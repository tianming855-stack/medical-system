package com.hospital.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hospital.medical.guard.CircuitBreaker;
import com.hospital.medical.guard.GuardProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 熔断器状态机测试：closed → open（失败率超阈值）→ half_open（等待期结束）→ closed（探测成功）。
 */
@SpringBootTest
class CircuitBreakerTest {

    @Autowired
    private CircuitBreaker breaker;
    @Autowired
    private GuardProperties properties;

    @BeforeEach
    void setUp() {
        properties.getBreaker().setEnabled(true);
        properties.getBreaker().setWindowSize(10);
        properties.getBreaker().setMinCalls(10);
        properties.getBreaker().setFailureRate(0.5);
        properties.getBreaker().setOpenSeconds(1);
        breaker.reset();
    }

    @Test
    @DisplayName("失败率达到阈值自动打开，打开期间请求直接被拒绝")
    void shouldOpenWhenFailureRateExceeded() {
        for (int i = 0; i < 10; i++) {
            assertTrue(breaker.tryAcquire());
            breaker.recordFailure();
        }
        assertEquals("OPEN", breaker.snapshot().get("state"));
        assertFalse(breaker.tryAcquire(), "熔断打开期间应拒绝请求，直接走降级");
        assertTrue(((Number) breaker.snapshot().get("rejectedCalls")).longValue() >= 1, "应统计到被拒绝的请求");
    }

    @Test
    @DisplayName("业务失败不足阈值时不打开，正常业务异常不影响健康度")
    void shouldStayClosedWhenFailuresBelowThreshold() {
        for (int i = 0; i < 10; i++) {
            breaker.tryAcquire();
            if (i < 3) {
                breaker.recordFailure();
            } else {
                breaker.recordSuccess();
            }
        }
        assertEquals("CLOSED", breaker.snapshot().get("state"), "失败率 30% 未达 50% 阈值");
    }

    @Test
    @DisplayName("等待期结束后进入半开，探测成功即关闭熔断")
    void shouldHalfOpenThenCloseAfterProbe() throws InterruptedException {
        for (int i = 0; i < 10; i++) {
            breaker.tryAcquire();
            breaker.recordFailure();
        }
        assertEquals("OPEN", breaker.snapshot().get("state"));
        Thread.sleep(1100);
        assertTrue(breaker.tryAcquire(), "等待期结束应放行探测请求");
        assertEquals("HALF_OPEN", breaker.snapshot().get("state"));
        breaker.recordSuccess();
        assertEquals("CLOSED", breaker.snapshot().get("state"));
    }
}
