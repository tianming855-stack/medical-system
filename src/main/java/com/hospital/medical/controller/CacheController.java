package com.hospital.medical.controller;

import com.hospital.medical.cache.CacheBenchmarkService;
import com.hospital.medical.cache.CacheRefreshTask;
import com.hospital.medical.cache.HotDataService;
import com.hospital.medical.cache.RedisCacheService;
import com.hospital.medical.common.Result;
import com.hospital.medical.security.RequireRole;
import com.hospital.medical.security.Role;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 缓存运维接口：查看命中率、对照压测、手动刷新与清理。
 * 全部限管理员，避免普通用户通过刷新接口反向压垮数据库。
 */
@RestController
@RequestMapping("/api/v1/cache")
@RequireRole(Role.ADMIN)
public class CacheController {

    private final RedisCacheService cache;
    private final HotDataService hotData;
    private final CacheBenchmarkService benchmark;
    private final CacheRefreshTask refreshTask;

    public CacheController(RedisCacheService cache, HotDataService hotData,
                           CacheBenchmarkService benchmark, CacheRefreshTask refreshTask) {
        this.cache = cache;
        this.hotData = hotData;
        this.benchmark = benchmark;
        this.refreshTask = refreshTask;
    }

    /** 运行状态：命中率、回源次数、击穿等待、降级次数、键数量与内存占用 */
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        return Result.ok(cache.stats());
    }

    /** 对照压测：同一读请求，直查库与走缓存的平均耗时 */
    @GetMapping("/benchmark")
    public Result<Map<String, Object>> benchmark(@RequestParam(defaultValue = "200") int rounds) {
        return Result.ok(benchmark.run(rounds));
    }

    /** 手动触发一次热点刷新（等同定时任务那一轮） */
    @PostMapping("/refresh")
    public Result<Map<String, Object>> refresh() {
        long begin = System.currentTimeMillis();
        refreshTask.refreshHotData();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("costMs", System.currentTimeMillis() - begin);
        r.put("message", "热点科室、医生缓存已重新加载并续期");
        return Result.ok("刷新成功", r);
    }

    /** 清空缓存：用于验证「删除后下一次请求重新回源」 */
    @DeleteMapping
    public Result<Map<String, Long>> clear() {
        return Result.ok("缓存已清空", hotData.evictAll());
    }
}
