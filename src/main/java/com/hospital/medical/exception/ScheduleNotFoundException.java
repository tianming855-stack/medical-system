package com.hospital.medical.exception;

/**
 * 排班不存在异常：医生在指定日期时段没有出诊安排。
 */
public class ScheduleNotFoundException extends BizException {

    public ScheduleNotFoundException() {
        super(404, "该医生在所选日期时段没有排班，请重新选择");
    }
}
