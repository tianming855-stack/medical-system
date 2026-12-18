package com.hospital.medical.cache;

/**
 * 缓存键规范。
 * 所有键统一前缀 med:，按「业务域:类型:标识」三段命名，
 * 这样既能用 SCAN med:dept:* 精确清理，也便于在 redis-cli 里辨认归属。
 */
public final class CacheKeys {

    private static final String PREFIX = "med:";
    /** 科室业务域前缀，用于整体清理 */
    public static final String DEPT_PREFIX = PREFIX + "dept:";
    /** 医生业务域前缀，用于整体清理 */
    public static final String DOCTOR_PREFIX = PREFIX + "doctor:";
    /** 科室列表 */
    public static final String DEPT_LIST = PREFIX + "dept:list";
    /** 科室详情 */
    public static final String DEPT_ITEM = PREFIX + "dept:item:";
    /** 医生列表 */
    public static final String DOCTOR_LIST = PREFIX + "doctor:list";
    /** 医生详情 */
    public static final String DOCTOR_ITEM = PREFIX + "doctor:item:";
    /** 按科室分组的医生 */
    public static final String DOCTOR_BY_DEPT = PREFIX + "doctor:dept:";
    /** 空值哨兵缓存（穿透防护） */
    public static final String NULL_SUFFIX = ":null";
    /** 重建缓存用的分布式锁 */
    public static final String LOCK = PREFIX + "lock:";

    private CacheKeys() {
    }
}
