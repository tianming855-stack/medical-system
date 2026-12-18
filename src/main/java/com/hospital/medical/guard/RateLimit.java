package com.hospital.medical.guard;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口限流注解，按“用户 + 接口名”维度做滑动窗口计数。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    /** 限流维度名称，参与 Redis 键，例如 booking */
    String name();

    /** 窗口内最大请求数，-1 表示取全局配置 */
    int capacity() default -1;

    /** 窗口长度（秒），-1 表示取全局配置 */
    int windowSeconds() default -1;
}
