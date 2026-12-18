package com.hospital.medical.monitor;

import com.hospital.medical.backup.BackupProperties;
import com.hospital.medical.backup.DatabaseBackupService;
import com.hospital.medical.config.UploadProperties;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 实验八：医疗系统自定义健康检查。
 *
 * <p>Spring Boot 自带的 db/redis 探针只能说明"连得上"，对业务没有意义。
 * 这里把医疗系统真正关心的四件事做成组件：</p>
 * <ol>
 *   <li>database：能否查询核心表，并给出科室/医生/患者/挂号条数（数据是否还在）；</li>
 *   <li>cache：Redis ping 与热点键数量；</li>
 *   <li>storage：影像上传目录是否可写、剩余空间；</li>
 *   <li>backup：最近一次备份距今多久（超过 26 小时视为不健康，能提前发现备份任务失效）。</li>
 * </ol>
 * 任一组件 DOWN 会让 /actuator/health 返回 503，可直接接给监控平台做告警。
 */
@Component("hospitalHealth")
public class HospitalHealthIndicator implements HealthIndicator {

    private final JdbcTemplate jdbcTemplate;
    private final StringRedisTemplate redisTemplate;
    private final UploadProperties uploadProperties;
    private final BackupProperties backupProperties;
    private final DatabaseBackupService backupService;

    public HospitalHealthIndicator(JdbcTemplate jdbcTemplate,
                                   StringRedisTemplate redisTemplate,
                                   UploadProperties uploadProperties,
                                   BackupProperties backupProperties,
                                   DatabaseBackupService backupService) {
        this.jdbcTemplate = jdbcTemplate;
        this.redisTemplate = redisTemplate;
        this.uploadProperties = uploadProperties;
        this.backupProperties = backupProperties;
        this.backupService = backupService;
    }

    @Override
    public Health health() {
        Health.Builder builder = Health.up();
        boolean allUp = true;

        // 1. 数据库与核心业务数据量
        try {
            Map<String, Object> counts = new LinkedHashMap<>();
            counts.put("department", count("department"));
            counts.put("doctor", count("doctor"));
            counts.put("patient", count("patient"));
            counts.put("registration", count("registration"));
            counts.put("prescription", count("prescription"));
            builder.withDetail("database", Map.of("status", "UP", "rows", counts));
        } catch (Exception ex) {
            allUp = false;
            builder.withDetail("database", Map.of("status", "DOWN", "error", String.valueOf(ex.getMessage())));
        }

        // 2. Redis 缓存
        try {
            String pong = redisTemplate.execute(connection -> connection.ping(), true);
            Long keys = redisTemplate.keys("med:*") == null ? 0L : (long) redisTemplate.keys("med:*").size();
            builder.withDetail("cache", Map.of("status", "UP", "ping", String.valueOf(pong), "hotKeys", keys));
        } catch (Exception ex) {
            allUp = false;
            builder.withDetail("cache", Map.of("status", "DOWN", "error", String.valueOf(ex.getMessage())));
        }

        // 3. 上传目录（医疗影像 / 处方图片）
        try {
            Path dir = Path.of(uploadProperties.getDir());
            Files.createDirectories(dir);
            boolean writable = Files.isWritable(dir);
            long freeMb = dir.toFile().getFreeSpace() / 1024 / 1024;
            if (!writable) {
                allUp = false;
            }
            builder.withDetail("storage", Map.of(
                    "status", writable ? "UP" : "DOWN",
                    "dir", dir.toString(),
                    "files", countFiles(dir),
                    "freeMb", freeMb));
        } catch (Exception ex) {
            allUp = false;
            builder.withDetail("storage", Map.of("status", "DOWN", "error", String.valueOf(ex.getMessage())));
        }

        // 4. 备份新鲜度
        try {
            LocalDateTime last = backupService.lastBackupTime();
            long ageHours = last == null ? -1 : Duration.between(last, LocalDateTime.now()).toHours();
            boolean fresh = last != null && ageHours <= 26;
            if (!fresh) {
                allUp = false;
            }
            builder.withDetail("backup", Map.of(
                    "status", fresh ? "UP" : "DOWN",
                    "dir", backupProperties.getDir(),
                    "lastBackup", last == null ? "从未备份" : last.toString(),
                    "ageHours", ageHours,
                    "files", backupService.listBackups().size()));
        } catch (Exception ex) {
            allUp = false;
            builder.withDetail("backup", Map.of("status", "DOWN", "error", String.valueOf(ex.getMessage())));
        }

        builder.withDetail("application", "医疗挂号系统 " + LocalDateTime.now());
        return allUp ? builder.up().build() : builder.down().build();
    }

    private Long count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    private long countFiles(Path dir) {
        File[] files = dir.toFile().listFiles();
        return files == null ? 0 : files.length;
    }
}
