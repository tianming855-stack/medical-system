package com.hospital.medical.guard;

import java.util.Collections;
import java.util.List;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * 基于 Redis ZSET 的滑动窗口限流器。
 *
 * <p>把每个请求当作一条带时间戳的成员写入 ZSET，窗口外的旧成员即时清理，
 * 计数小于阈值才放行，从而精确控制“最近 N 秒最多 M 次”，比固定窗口没有边界突刺问题。</p>
 *
 * <p>Redis 不可用时选择“放行 + 计数”，保证限流组件本身不成为单点故障，
 * 这与熔断降级的整体思路一致：保护核心链路可用性优先。</p>
 */
@Component
public class SlidingWindowRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(SlidingWindowRateLimiter.class);

    /** KEYS[1]=限流键 ARGV: 当前毫秒、窗口毫秒、阈值、请求唯一标识 */
    private static final String LUA = """
            local key = KEYS[1]
            local now = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])
            local limit = tonumber(ARGV[3])
            local member = ARGV[4]
            redis.call('ZREMRANGEBYSCORE', key, 0, now - window)
            local count = redis.call('ZCARD', key)
            if count < limit then
                redis.call('ZADD', key, now, member)
                redis.call('PEXPIRE', key, window)
                return {1, limit - count - 1, 0}
            end
            local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
            local retry = window
            if oldest[2] then
                retry = tonumber(oldest[2]) + window - now
                if retry < 0 then retry = 0 end
            end
            return {0, 0, retry}
            """;

    private static final DefaultRedisScript<List> SCRIPT =
            new DefaultRedisScript<>(LUA, List.class);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 尝试获取一次通行资格。
     *
     * @return 长度 3 的数组：是否放行、剩余额度、建议重试毫秒数
     */
    public long[] tryAcquire(String key, int capacity, int windowSeconds, String member) {
        long now = System.currentTimeMillis();
        long window = windowSeconds * 1000L;
        try {
            List<?> result = stringRedisTemplate.execute(SCRIPT,
                    Collections.singletonList(key),
                    String.valueOf(now), String.valueOf(window), String.valueOf(capacity), member);
            if (result == null || result.size() < 3) {
                return new long[]{1, capacity, 0};
            }
            return new long[]{
                    Long.parseLong(String.valueOf(result.get(0))),
                    Long.parseLong(String.valueOf(result.get(1))),
                    Long.parseLong(String.valueOf(result.get(2)))};
        } catch (Exception e) {
            // 降级：限流器故障时放行，避免整条业务线被拖死
            log.warn("限流器执行失败，本次放行 key={} err={}", key, e.getMessage());
            return new long[]{1, capacity, 0};
        }
    }

    /** 清空某个键，便于压测前复位 */
    public void reset(String key) {
        try {
            stringRedisTemplate.delete(key);
        } catch (Exception e) {
            log.warn("清空限流键失败 key={} err={}", key, e.getMessage());
        }
    }
}
