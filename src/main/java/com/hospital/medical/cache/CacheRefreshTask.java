package com.hospital.medical.cache;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 缓存定时任务，包含两条独立的计划：
 * 1. 热点刷新（默认每 5 分钟）：把科室、医生列表重新加载并覆盖写入，
 *    同时给本轮被频繁读取的键续期（touch），让热点数据「不过期」，
 *    这样即便流量高峰也几乎不会触发回源，进一步降低雪崩概率。
 * 2. 过期清理（默认每 1 分钟）：扫描并删除没有过期时间的僵尸键
 *    （例如进程崩溃前未释放的锁），避免内存被无 TTL 的键长期占用。
 */
@Component
public class CacheRefreshTask {

    private static final Logger log = LoggerFactory.getLogger(CacheRefreshTask.class);
    /** 续期阈值：本轮被读超过该次数视为热点 */
    private static final int HOT_THRESHOLD = 20;

    private final HotDataService hotData;
    private final RedisCacheService cache;
    private final CacheProperties props;

    public CacheRefreshTask(HotDataService hotData, RedisCacheService cache, CacheProperties props) {
        this.hotData = hotData;
        this.cache = cache;
        this.props = props;
    }

    /** 热点数据定时刷新与续期 */
    @Scheduled(cron = "${medical.cache.refresh-cron:0 */5 * * * ?}")
    public void refreshHotData() {
        long begin = System.currentTimeMillis();
        try {
            // 覆盖写入，等价于「主动预热」，用户请求永远不用等冷启动
            hotData.listDepartments();
            hotData.listDoctors();
            int renewed = 0;
            Map<String, Integer> hot = hotData.hotspots(HOT_THRESHOLD);
            for (Map.Entry<String, Integer> e : hot.entrySet()) {
                String key = e.getKey();
                long ttl = key.startsWith(CacheKeys.DOCTOR_PREFIX)
                        ? props.getDoctorTtl() : props.getDeptTtl();
                if (cache.touch(key, ttl)) {
                    renewed++;
                }
            }
            hotData.resetHotspots();
            log.info("缓存热点刷新完成：热点键 {} 个，续期 {} 个，耗时 {} ms",
                    hot.size(), renewed, System.currentTimeMillis() - begin);
        } catch (Exception e) {
            log.warn("缓存热点刷新失败：{}", e.getMessage());
        }
    }

    /** 清理没有 TTL 的僵尸键（锁、异常中断残留） */
    @Scheduled(cron = "0 */1 * * * ?")
    public void cleanStaleKeys() {
        long removed = cache.deleteByPrefix(CacheKeys.LOCK);
        if (removed > 0) {
            log.info("清理僵尸锁 {} 个", removed);
        }
    }
}
