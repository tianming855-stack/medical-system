package com.hospital.medical.lock;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Redisson 分布式锁注解。
 *
 * <p>方法级生效，key 支持 SpEL 表达式（可引用方法入参，例如 {@code #request.doctorId}）。
 * 切面在事务提交前加锁、提交后释放，保证“查余量 → 扣号源 → 写挂号”整段临界区互斥。</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface DistributedLock {

    /** 锁 key，支持 SpEL；最终键会加上 med:lock: 前缀 */
    String key();

    /** 最长等待时间（毫秒），超时仍抢不到锁即快速失败 */
    long waitMillis() default 3000;

    /** 锁租约（毫秒），防止持锁线程宕机后死锁 */
    long leaseMillis() default 8000;

    /** 抢锁失败时返回给调用方的提示 */
    String failMessage() default "当前号源正在被其他请求处理，请稍后重试";
}

