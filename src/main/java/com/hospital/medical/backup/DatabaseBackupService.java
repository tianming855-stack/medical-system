package com.hospital.medical.backup;

import com.hospital.medical.exception.BizException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 实验八：医疗数据备份与恢复服务。
 *
 * <p>实现思路：</p>
 * <ol>
 *   <li>备份用 mysqldump 的 --single-transaction（InnoDB 一致性快照，不锁表），
 *       输出后立即 gzip 压缩并写 ​.sha256 校验文件，避免"备份文件坏了却不知道"；</li>
 *   <li>文件名带时间戳 medical_system_yyyyMMdd_HHmmss.sql.gz，天然按时间排序；</li>
 *   <li>保留策略：超过 keepDays 天自动删除（默认 7 天），磁盘不会被写满；</li>
 *   <li>恢复前把当前库先做一次 pre-restore 备份，恢复失败还能回退，避免越恢复越糟；</li>
 *   <li>恢复只允许传目录内的文件名，禁止路径穿越（../ 之类直接拒绝）。</li>
 * </ol>
 */
@Service
public class DatabaseBackupService {

    private static final Logger log = LoggerFactory.getLogger(DatabaseBackupService.class);
    private static final DateTimeFormatter NAME_FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final BackupProperties props;

    public DatabaseBackupService(BackupProperties props) {
        this.props = props;
    }

    /** 执行一次全库备份，返回备份文件名 */
    public BackupFile backup() {
        try {
            Path dir = Path.of(props.getDir());
            Files.createDirectories(dir);
            String name = props.getDatabase() + "_" + LocalDateTime.now().format(NAME_FMT) + ".sql.gz";
            Path target = dir.resolve(name);
            // 实验八修复：同一秒内连续备份（定时任务与手工备份撞车、或"恢复前快照"与备份同名）
            // 会导致后一次覆盖前一次，甚至把准备恢复的文件覆盖掉。这里保证文件名唯一。
            int seq = 1;
            while (Files.exists(target)) {
                name = props.getDatabase() + "_" + LocalDateTime.now().format(NAME_FMT)
                        + "_" + seq + ".sql.gz";
                target = dir.resolve(name);
                seq++;
            }
            Path tmp = dir.resolve(name + ".tmp");

            List<String> cmd = new ArrayList<>(List.of(
                    props.mysqldumpPath(),
                    "--host=" + props.getHost(),
                    "--port=" + props.getPort(),
                    "--user=" + props.getUsername(),
                    "--single-transaction",
                    "--quick",
                    "--routines",
                    "--triggers",
                    "--default-character-set=utf8mb4",
                    "--databases", props.getDatabase()));
            long start = System.currentTimeMillis();
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.environment().put("MYSQL_PWD", props.getPassword());
            pb.redirectErrorStream(true);
            Process process = pb.start();

            // 流必须在 move 之前关闭：Windows 上文件句柄未释放会导致"另一个程序正在使用此文件"
            try (InputStream in = process.getInputStream();
                 OutputStream out = new GZIPOutputStream(new BufferedOutputStream(new FileOutputStream(tmp.toFile())))) {
                in.transferTo(out);
                out.flush();
            }
            if (!process.waitFor(120, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                Files.deleteIfExists(tmp);
                throw new BizException(500, "备份超时（超过 120 秒）");
            }
            if (process.exitValue() != 0) {
                String err = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                Files.deleteIfExists(tmp);
                throw new BizException(500, "mysqldump 退出码 " + process.exitValue() + "：" + err);
            }
            Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            String sha = sha256(target);
            Files.writeString(dir.resolve(name + ".sha256"), sha, StandardCharsets.UTF_8);
            long cost = System.currentTimeMillis() - start;
            log.info("数据库备份完成 file={} size={}KB cost={}ms sha256={}",
                    name, Files.size(target) / 1024, cost, sha.substring(0, 16));
            cleanExpired();
            return toInfo(target);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("数据库备份失败：{}", ex.getMessage(), ex);
            throw new BizException(500, "备份失败：" + ex.getMessage());
        }
    }

    /** 备份文件列表，按时间倒序 */
    public List<BackupFile> listBackups() {
        List<BackupFile> list = new ArrayList<>();
        Path dir = Path.of(props.getDir());
        if (!Files.isDirectory(dir)) {
            return list;
        }
        try (var stream = Files.list(dir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".sql.gz"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .forEach(p -> list.add(toInfo(p)));
        } catch (IOException ex) {
            log.warn("读取备份目录失败：{}", ex.getMessage());
        }
        return list;
    }

    /** 最近一次备份时间，没有备份返回 null（健康检查用） */
    public LocalDateTime lastBackupTime() {
        List<BackupFile> list = listBackups();
        return list.isEmpty() ? null : list.get(0).time();
    }

    /** 从指定备份文件恢复，返回耗时与恢复前快照名 */
    public RestoreResult restore(String name) {
        if (name == null || name.isBlank() || name.contains("..") || name.contains("/") || name.contains("\\")
                || !name.matches("[A-Za-z0-9_.\\-]+\\.sql\\.gz")) {
            throw new BizException(400, "备份文件名不合法，只允许当前备份目录内的 .sql.gz 文件");
        }
        Path file = Path.of(props.getDir()).resolve(name);
        if (!Files.exists(file)) {
            throw new BizException(404, "备份文件不存在：" + name);
        }
        String preRestore = null;
        try {
            // 恢复前先给当前库拍一张快照，失败可回退
            preRestore = backup().name();
            long start = System.currentTimeMillis();
            List<String> cmd = List.of(
                    props.mysqlPath(),
                    "--host=" + props.getHost(),
                    "--port=" + props.getPort(),
                    "--user=" + props.getUsername(),
                    "--default-character-set=utf8mb4",
                    "--binary-mode",
                    props.getDatabase());
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.environment().put("MYSQL_PWD", props.getPassword());
            pb.redirectErrorStream(true);
            Process process = pb.start();
            try (InputStream in = new GZIPInputStream(new FileInputStream(file.toFile()));
                 OutputStream stdin = process.getOutputStream()) {
                in.transferTo(stdin);
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!process.waitFor(180, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new BizException(500, "恢复超时（超过 180 秒）");
            }
            if (process.exitValue() != 0) {
                throw new BizException(500, "mysql 导入失败，退出码 " + process.exitValue() + "：" + output);
            }
            long cost = System.currentTimeMillis() - start;
            log.warn("数据库已从备份恢复 file={} cost={}ms preRestore={}", name, cost, preRestore);
            return new RestoreResult(name, preRestore, cost);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("恢复失败：{}", ex.getMessage(), ex);
            throw new BizException(500, "恢复失败：" + ex.getMessage());
        }
    }

    /** 清理过期备份，保留 keepDays 天内 */
    public int cleanExpired() {
        int removed = 0;
        LocalDateTime deadline = LocalDateTime.now().minusDays(props.getKeepDays());
        for (BackupFile f : listBackups()) {
            if (f.time().isBefore(deadline)) {
                try {
                    Files.deleteIfExists(Path.of(props.getDir()).resolve(f.name()));
                    Files.deleteIfExists(Path.of(props.getDir()).resolve(f.name() + ".sha256"));
                    removed++;
                    log.info("清理过期备份 {}", f.name());
                } catch (IOException ex) {
                    log.warn("清理备份失败 {}：{}", f.name(), ex.getMessage());
                }
            }
        }
        return removed;
    }

    private BackupFile toInfo(Path p) {
        try {
            BasicFileAttributes attrs = Files.readAttributes(p, BasicFileAttributes.class);
            LocalDateTime time = LocalDateTime.ofInstant(attrs.creationTime().toInstant(),
                    java.time.ZoneId.systemDefault());
            // Windows 上 creationTime 可能等于复制时间，用文件名时间兜底
            String fileName = p.getFileName().toString();
            try {
                String stamp = fileName.replace(props.getDatabase() + "_", "").replace(".sql.gz", "");
                time = LocalDateTime.parse(stamp, NAME_FMT);
            } catch (Exception ignore) {
                // 文件名不符合规范时保留创建时间
            }
            return new BackupFile(fileName, attrs.size(), time);
        } catch (IOException ex) {
            return new BackupFile(p.getFileName().toString(), 0, LocalDateTime.now());
        }
    }

    private String sha256(Path file) throws Exception {
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) > 0) {
                digest.update(buf, 0, len);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : digest.digest()) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    /** 备份文件描述 */
    public record BackupFile(String name, long sizeBytes, LocalDateTime time) {
        public long sizeKb() {
            return sizeBytes / 1024;
        }
    }

    /** 恢复结果 */
    public record RestoreResult(String restoredFile, String preRestoreSnapshot, long costMillis) {
    }
}
