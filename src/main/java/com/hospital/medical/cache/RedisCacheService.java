package com.hospital.medical.cache;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * 通用缓存服务：Cache-Aside 模式的统一入口。
 *
 * 三个经典问题的处理：
 * 1. 缓存穿透：查不到的数据写一个短 TTL 的空值哨兵（"NULL"），
 *    后续请求直接命中哨兵返回空，不再每一次都落到数据库。
 * 2. 缓存击穿：热点键过期瞬间用 SETNX 抢分布式锁，只有一个线程回源重建，
 *    其余线程短暂自旋等待，拿不到锁也不阻塞过久（有兜底直查）。
 * 3. 缓存雪崩：写入时给 TTL 加 ±jitterRatio 的随机抖动，
 *    再配合定时任务提前续期，避免大批键在同一秒集体失效。
 *
 * 所有 Redis 异常都被吞掉并降级为「直接查库」，
 * 保证缓存不可用时业务仍然可用（对医疗系统而言可用性优先）。
 */
@Service
public class RedisCacheService {

    private static final Logger log = LoggerFactory.getLogger(RedisCacheService.class);
    /** 空值哨兵：与正常 JSON 不可能相同 */
    public static final String NULL_VALUE = "NULL";

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final CacheProperties props;

    private final AtomicLong hit = new AtomicLong();
    private final AtomicLong miss = new AtomicLong();
    private final AtomicLong load = new AtomicLong();
    private final AtomicLong lockWait = new AtomicLong();
    private final AtomicLong nullHit = new AtomicLong();
    private final AtomicLong degraded = new AtomicLong();

    public RedisCacheService(StringRedisTemplate redis, ObjectMapper mapper, CacheProperties props) {
        this.redis = redis;
        this.mapper = mapper;
        this.props = props;
    }

    /**
     * 读缓存，未命中则回源并回填。
     *
     * @param key      缓存键
     * @param type     反序列化类型（支持泛型，如 List&lt;Department&gt;）
     * @param loader   回源函数，返回 null 表示数据库中确实不存在
     * @param ttlSeconds 逻辑有效期，实际写入会叠加随机抖动
     */
    public <T> T getOrLoad(String key, TypeReference<T> type, Loader<T> loader, long ttlSeconds) {
        if (!props.isEnabled()) {
            return loader.load();
        }
        // 1. 先读缓存
        Optional<String> cached = read(key);
        if (cached.isPresent()) {
            String raw = cached.get();
            if (NULL_VALUE.equals(raw)) {
                nullHit.incrementAndGet();
                hit.incrementAndGet();
                return null;
            }
            try {
                hit.incrementAndGet();
                return mapper.readValue(raw, type);
            } catch (Exception e) {
                // 脏数据：删掉后按未命中处理，避免一直报错
                log.warn("缓存反序列化失败，删除键 {}：{}", key, e.getMessage());
                delete(key);
            }
        }

        // 2. 未命中：抢锁，只有一个线程回源
        miss.incrementAndGet();
        String lockKey = CacheKeys.LOCK + key;
        boolean locked = tryLock(lockKey);
        try {
            if (locked) {
                return rebuild(key, type, loader, ttlSeconds);
            }
            // 3. 没抢到锁：短暂自旋等待重建结果，避免同时压垮数据库
            lockWait.incrementAndGet();
            for (int i = 0; i < 40; i++) {
                sleepQuietly(50);
                Optional<String> again = read(key);
                if (again.isPresent()) {
                    String raw = again.get();
                    if (NULL_VALUE.equals(raw)) {
                        nullHit.incrementAndGet();
                        return null;
                    }
                    try {
                        return mapper.readValue(raw, type);
                    } catch (Exception ignore) {
                        break;
                    }
                }
            }
            // 4. 兜底：等待超时仍无结果，本次直接查库（不做缓存写入，避免重复）
            return loader.load();
        } finally {
            if (locked) {
                unlock(lockKey);
            }
        }
    }

    /** 回源并写入，包含空值哨兵与 TTL 抖动 */
    private <T> T rebuild(String key, TypeReference<T> type, Loader<T> loader, long ttlSeconds) {
        load.incrementAndGet();
        T value = loader.load();
        try {
            if (value == null) {
                // 穿透防护：短 TTL 的空值哨兵
                redis.opsForValue().set(key, NULL_VALUE, Duration.ofSeconds(props.getNullTtl()));
            } else {
                redis.opsForValue().set(key, mapper.writeValueAsString(value),
                        Duration.ofSeconds(jitterTtl(ttlSeconds)));
            }
        } catch (Exception e) {
            log.warn("写入缓存失败 key={}：{}", key, e.getMessage());
        }
        return value;
    }

    /** 计算带随机抖动的 TTL，避免批量键同时过期引发雪崩 */
    private long jitterTtl(long ttlSeconds) {
        double ratio = props.getJitterRatio();
        if (ratio <= 0) {
            return ttlSeconds;
        }
        long delta = (long) (ttlSeconds * ratio);
        if (delta <= 0) {
            return ttlSeconds;
        }
        return ttlSeconds + ThreadLocalRandom.current().nextLong(-delta, delta + 1);
    }

    public Optional<String> read(String key) {
        try {
            return Optional.ofNullable(redis.opsForValue().get(key));
        } catch (DataAccessException e) {
            degraded.incrementAndGet();
            log.warn("Redis 读取失败，降级直查数据库：{}", e.getMessage());
            return Optional.empty();
        }
    }

    /** 强制刷新：覆盖写入并返回剩余有效期 */
    public <T> void put(String key, T value, long ttlSeconds) {
        try {
            redis.opsForValue().set(key, mapper.writeValueAsString(value),
                    Duration.ofSeconds(jitterTtl(ttlSeconds)));
        } catch (Exception e) {
            degraded.incrementAndGet();
            log.warn("缓存写入失败 key={}：{}", key, e.getMessage());
        }
    }

    /** 仅续期，不改变值；定时任务用它把热点键的过期时间往后推 */
    public boolean touch(String key, long ttlSeconds) {
        try {
            return Boolean.TRUE.equals(redis.expire(key, Duration.ofSeconds(jitterTtl(ttlSeconds))));
        } catch (DataAccessException e) {
            degraded.incrementAndGet();
            return false;
        }
    }

    public long ttl(String key) {
        try {
            Long t = redis.getExpire(key);
            return t == null ? -2 : t;
        } catch (DataAccessException e) {
            return -2;
        }
    }

    public void delete(String key) {
        try {
            redis.delete(key);
        } catch (DataAccessException e) {
            degraded.incrementAndGet();
        }
    }

    /** 按前缀批量删除，用于科室/医生写操作后的缓存失效 */
    public long deleteByPrefix(String prefix) {
        long removed = 0;
        try {
            ScanOptions options = ScanOptions.scanOptions().match(prefix + "*").count(200).build();
            List<String> keys = new ArrayList<>();
            try (Cursor<byte[]> cursor = redis.executeWithStickyConnection(
                    (RedisConnection conn) -> conn.keyCommands().scan(options))) {
                if (cursor != null) {
                    while (cursor.hasNext()) {
                        keys.add(new String(cursor.next()));
                    }
                }
            }
            if (!keys.isEmpty()) {
                Long n = redis.delete(keys);
                removed = n == null ? 0 : n;
            }
        } catch (Exception e) {
            degraded.incrementAndGet();
            log.warn("按前缀清理缓存失败 {}：{}", prefix, e.getMessage());
        }
        return removed;
    }

    private boolean tryLock(String key) {
        try {
            Boolean ok = redis.opsForValue().setIfAbsent(key, "1", props.getLockTtl());
            return Boolean.TRUE.equals(ok);
        } catch (DataAccessException e) {
            degraded.incrementAndGet();
            return true; // 降级：拿不到锁机制就直接回源
        }
    }

    private void unlock(String key) {
        try {
            redis.delete(key);
        } catch (DataAccessException ignore) {
            // 锁有 TTL 兜底，删不掉也会自动过期
        }
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 统计快照，报告中的命中率与收益对比取自这里 */
    public Map<String, Object> stats() {
        long h = hit.get();
        long m = miss.get();
        long total = h + m;
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("enabled", props.isEnabled());
        map.put("hit", h);
        map.put("miss", m);
        map.put("hitRate", total == 0 ? 0.0 : Math.round(h * 10000.0 / total) / 100.0);
        map.put("dbLoad", load.get());
        map.put("lockWait", lockWait.get());
        map.put("nullHit", nullHit.get());
        map.put("degraded", degraded.get());
        map.put("deptTtl", props.getDeptTtl());
        map.put("doctorTtl", props.getDoctorTtl());
        map.put("jitterRatio", props.getJitterRatio());
        try {
            Set<String> keys = redis.keys("med:*");
            map.put("keyCount", keys == null ? 0 : keys.size());
            String used = redis.execute((RedisCallback<String>) conn -> {
                java.util.Properties info = conn.serverCommands().info("memory");
                return info == null ? null : info.getProperty("used_memory_human");
            });
            map.put("usedMemory", used == null ? "unknown" : used);
        } catch (Exception e) {
            map.put("keyCount", -1);
            map.put("usedMemory", "unavailable");
        }
        return map;
    }

    /** 重置统计，便于做对照压测 */
    public void resetStats() {
        hit.set(0);
        miss.set(0);
        load.set(0);
        lockWait.set(0);
        nullHit.set(0);
        degraded.set(0);
    }

    /** 回源函数 */
    @FunctionalInterface
    public interface Loader<T> {
        T load();
    }
}
