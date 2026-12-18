package com.hospital.medical.backup;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 医疗数据备份参数，对应 application.yml 的 medical.backup 节点。
 */
@Component
@ConfigurationProperties(prefix = "medical.backup")
public class BackupProperties {

    /** 备份文件目录 */
    private String dir = "D:/medical-backup";
    /** 定时备份 cron，默认每天 02:30 */
    private String cron = "0 30 2 * * ?";
    /** 备份保留天数，超期自动清理 */
    private int keepDays = 7;
    /** mysqldump / mysql 客户端所在目录 */
    private String binDir = "C:/Program Files/MySQL/MySQL Server 8.0/bin";
    /** 数据库连接参数（与数据源保持一致） */
    private String host = "localhost";
    private int port = 3306;
    private String database = "medical_system";
    private String username = "medical";
    private String password = "Medical@2026";

    public String mysqldumpPath() {
        return binDir.replace("\\", "/") + "/mysqldump.exe";
    }

    public String mysqlPath() {
        return binDir.replace("\\", "/") + "/mysql.exe";
    }

    public String getDir() {
        return dir;
    }

    public void setDir(String dir) {
        this.dir = dir;
    }

    public String getCron() {
        return cron;
    }

    public void setCron(String cron) {
        this.cron = cron;
    }

    public int getKeepDays() {
        return keepDays;
    }

    public void setKeepDays(int keepDays) {
        this.keepDays = keepDays;
    }

    public String getBinDir() {
        return binDir;
    }

    public void setBinDir(String binDir) {
        this.binDir = binDir;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getDatabase() {
        return database;
    }

    public void setDatabase(String database) {
        this.database = database;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
