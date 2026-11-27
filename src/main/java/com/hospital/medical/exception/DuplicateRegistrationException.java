package com.hospital.medical.exception;

/**
 * 重复挂号异常：同一患者对同一排班（医生 + 日期 + 时段）已有待诊/就诊中记录。
 */
public class DuplicateRegistrationException extends BizException {

    public DuplicateRegistrationException() {
        super(409, "您今日已挂号该医生同一时段，请勿重复挂号");
    }
}
