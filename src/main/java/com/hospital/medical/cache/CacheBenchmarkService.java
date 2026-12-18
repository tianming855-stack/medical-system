package com.hospital.medical.cache;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hospital.medical.entity.Doctor;
import com.hospital.medical.mapper.DoctorMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 缓存收益对照压测：同一批读请求分别走「直查数据库」与「走缓存」，
 * 统计平均耗时、吞吐与命中率，为报告提供可复现的数据。
 */
@Service
public class CacheBenchmarkService {

    private final DoctorMapper doctorMapper;
    private final HotDataService hotData;
    private final RedisCacheService cache;

    public CacheBenchmarkService(DoctorMapper doctorMapper, HotDataService hotData,
                                 RedisCacheService cache) {
        this.doctorMapper = doctorMapper;
        this.hotData = hotData;
        this.cache = cache;
    }

    public Map<String, Object> run(int rounds) {
        int n = Math.max(10, Math.min(rounds, 1000));
        // 预热，避免把首次建连算进缓存耗时
        hotData.listDoctors();
        for (int i = 0; i < 20; i++) {
            doctorMapper.selectList(new LambdaQueryWrapper<Doctor>().orderByAsc(Doctor::getId));
            hotData.listDoctors();
        }

        long dbStart = System.nanoTime();
        for (int i = 0; i < n; i++) {
            doctorMapper.selectList(new LambdaQueryWrapper<Doctor>().orderByAsc(Doctor::getId));
        }
        long dbNanos = System.nanoTime() - dbStart;

        cache.resetStats();
        long cacheStart = System.nanoTime();
        for (int i = 0; i < n; i++) {
            hotData.listDoctors();
        }
        long cacheNanos = System.nanoTime() - cacheStart;
        Map<String, Object> stats = cache.stats();

        double dbAvg = round2(dbNanos / 1_000_000.0 / n);
        double cacheAvg = round2(cacheNanos / 1_000_000.0 / n);

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("rounds", n);
        r.put("dbAvgMs", dbAvg);
        r.put("cacheAvgMs", cacheAvg);
        r.put("dbTotalMs", round2(dbNanos / 1_000_000.0));
        r.put("cacheTotalMs", round2(cacheNanos / 1_000_000.0));
        r.put("speedup", cacheAvg == 0 ? 0 : round2(dbAvg / cacheAvg));
        r.put("hit", stats.get("hit"));
        r.put("miss", stats.get("miss"));
        r.put("hitRate", stats.get("hitRate"));
        return r;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
