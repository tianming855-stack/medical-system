package com.hospital.medical.cache;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 缓存策略参数，对应 application.yml 的 medical.cache 节点。
 * 把这些值外置，是为了让 TTL、抖动比例、锁时长可以在不重新编译的情况下调整。
 */
@Component
@ConfigurationProperties(prefix = "medical.cache")
public class CacheProperties {

    /** 科室列表缓存有效期（秒） */
    private long deptTtl = 600;
    /** 医生数据缓存有效期（秒） */
    private long doctorTtl = 300;
    /** 空值缓存有效期（秒），用于抵御缓存穿透 */
    private long nullTtl = 60;
    /** 随机抖动比例，用于打散过期时间，抵御缓存雪崩 */
    private double jitterRatio = 0.2;
    /** 热点数据定时刷新表达式 */
    private String refreshCron = "0 */5 * * * ?";
    /** 防击穿的分布式锁持有时长 */
    private Duration lockTtl = Duration.ofSeconds(3);
    /** 缓存开关，压测对照时可临时关闭 */
    private boolean enabled = true;

    public long getDeptTtl() {
        return deptTtl;
    }

    public void setDeptTtl(long deptTtl) {
        this.deptTtl = deptTtl;
    }

    public long getDoctorTtl() {
        return doctorTtl;
    }

    public void setDoctorTtl(long doctorTtl) {
        this.doctorTtl = doctorTtl;
    }

    public long getNullTtl() {
        return nullTtl;
    }

    public void setNullTtl(long nullTtl) {
        this.nullTtl = nullTtl;
    }

    public double getJitterRatio() {
        return jitterRatio;
    }

    public void setJitterRatio(double jitterRatio) {
        this.jitterRatio = jitterRatio;
    }

    public String getRefreshCron() {
        return refreshCron;
    }

    public void setRefreshCron(String refreshCron) {
        this.refreshCron = refreshCron;
    }

    public Duration getLockTtl() {
        return lockTtl;
    }

    public void setLockTtl(Duration lockTtl) {
        this.lockTtl = lockTtl;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
