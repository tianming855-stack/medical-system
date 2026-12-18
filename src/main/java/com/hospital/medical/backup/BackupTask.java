package com.hospital.medical.backup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 实验八：医疗数据定时备份任务。
 *
 * <p>每天 02:30 低峰期执行一次全库备份（cron 可在 application.yml 调整），
 * 备份完成后自动清理过期文件。即使任务抛异常也不会影响其它定时任务。</p>
 */
@Component
public class BackupTask {

    private static final Logger log = LoggerFactory.getLogger(BackupTask.class);

    private final DatabaseBackupService backupService;

    public BackupTask(DatabaseBackupService backupService) {
        this.backupService = backupService;
    }

    @Scheduled(cron = "${medical.backup.cron:0 30 2 * * ?}")
    public void scheduledBackup() {
        log.info("定时备份任务开始执行");
        try {
            DatabaseBackupService.BackupFile file = backupService.backup();
            log.info("定时备份任务完成：{} 大小 {}KB 保留 {} 份",
                    file.name(), file.sizeKb(), backupService.listBackups().size());
        } catch (Exception ex) {
            // 备份失败必须是 ERROR 级别：它意味着灾难来临时没有可恢复的数据
            log.error("定时备份任务失败：{}", ex.getMessage(), ex);
        }
    }
}
