package com.hospital.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hospital.medical.guard.SlidingWindowRateLimiter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 滑动窗口限流器单元测试：验证“窗口内前 N 次放行、第 N+1 次拒绝”，
 * 以及窗口滑过后额度自动恢复。
 */
@SpringBootTest
class SlidingWindowRateLimiterTest {

    @Autowired
    private SlidingWindowRateLimiter rateLimiter;

    private String key;

    @BeforeEach
    void setUp() {
        key = "med:rl:test:" + UUID.randomUUID();
        rateLimiter.reset(key);
    }

    @Test
    @DisplayName("窗口内配额用完即拒绝，且返回可重试时间")
    void shouldRejectWhenQuotaExhausted() {
        int capacity = 3;
        int window = 5;
        List<Long> allowed = new ArrayList<>();
        long retryMillis = 0;
        for (int i = 0; i < 5; i++) {
            long[] result = rateLimiter.tryAcquire(key, capacity, window, "req-" + i);
            allowed.add(result[0]);
            if (result[0] == 0) {
                retryMillis = result[2];
            }
        }
        assertEquals(List.of(1L, 1L, 1L, 0L, 0L), allowed, "前 3 次放行，后 2 次应被限流");
        assertTrue(retryMillis > 0 && retryMillis <= window * 1000L, "重试等待时间应落在窗口内");
    }

    @Test
    @DisplayName("窗口滑过后配额恢复，体现滑动而非固定窗口")
    void shouldRecoverAfterWindowSlide() throws InterruptedException {
        rateLimiter.reset(key);
        for (int i = 0; i < 2; i++) {
            assertEquals(1L, rateLimiter.tryAcquire(key, 2, 2, "a-" + i)[0]);
        }
        assertEquals(0L, rateLimiter.tryAcquire(key, 2, 2, "a-2")[0], "配额用尽应拒绝");
        Thread.sleep(2100);
        assertEquals(1L, rateLimiter.tryAcquire(key, 2, 2, "a-3")[0], "窗口滑过后应重新放行");
    }

    @Test
    @DisplayName("剩余额度随请求递减，便于前端提示")
    void shouldReportRemainingQuota() {
        rateLimiter.reset(key);
        long[] first = rateLimiter.tryAcquire(key, 5, 10, "r1");
        long[] second = rateLimiter.tryAcquire(key, 5, 10, "r2");
        assertEquals(1L, first[0]);
        assertEquals(4L, first[1]);
        assertEquals(3L, second[1]);
        assertFalse(second[0] == 0L, "额度未用尽不应拒绝");
    }
}
