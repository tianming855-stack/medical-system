package com.hospital.medical.sensitive;

/**
 * 敏感数据类型，决定脱敏规则。
 */
public enum SensitiveType {

    /** 身份证号：保留前 6 位与后 4 位 */
    ID_CARD,
    /** 手机号：保留前 3 位与后 4 位 */
    PHONE,
    /** 姓名：仅保留姓氏首字 */
    NAME,
    /** 住址：仅保留到区县一级 */
    ADDRESS,
    /** 诊疗记录 / 诊断结论：仅保留首字，其余打码 */
    MEDICAL
}
