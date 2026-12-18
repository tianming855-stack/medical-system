package com.hospital.medical.controller;

import com.hospital.medical.backup.BackupProperties;
import com.hospital.medical.backup.DatabaseBackupService;
import com.hospital.medical.common.Result;
import com.hospital.medical.security.RequireRole;
import com.hospital.medical.security.Role;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 实验八：备份运维接口（仅管理员）。
 * 定时任务负责每天自动备份，这里提供手工触发、查看与恢复入口，便于演练故障恢复。
 */
@RestController
@RequestMapping("/api/v1/ops/backup")
@RequireRole(Role.ADMIN)
public class BackupController {

    @Resource
    private DatabaseBackupService backupService;

    @Resource
    private BackupProperties backupProperties;

    /** 备份策略：目录、cron、保留天数、客户端路径 */
    @GetMapping("/policy")
    public Result<Map<String, Object>> policy() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dir", backupProperties.getDir());
        data.put("cron", backupProperties.getCron());
        data.put("keepDays", backupProperties.getKeepDays());
        data.put("database", backupProperties.getDatabase());
        data.put("tool", backupProperties.mysqldumpPath());
        return Result.ok(data);
    }

    /** 备份文件列表 */
    @GetMapping("/list")
    public Result<List<DatabaseBackupService.BackupFile>> list() {
        return Result.ok(backupService.listBackups());
    }

    /** 立即备份一次 */
    @PostMapping("/run")
    public Result<DatabaseBackupService.BackupFile> run() {
        return Result.ok("备份完成", backupService.backup());
    }

    /** 从指定备份文件恢复 */
    @PostMapping("/restore")
    public Result<DatabaseBackupService.RestoreResult> restore(@RequestParam String name) {
        return Result.ok("恢复完成", backupService.restore(name));
    }

    /** 清理过期备份 */
    @PostMapping("/clean")
    public Result<Integer> clean() {
        int removed = backupService.cleanExpired();
        return Result.ok("已清理 " + removed + " 个过期备份", removed);
    }
}
