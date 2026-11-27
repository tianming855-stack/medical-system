package com.hospital.medical.exception;

/**
 * 号源已满异常：排班剩余号源为 0 时抛出，挂号事务不再落库。
 */
public class NoSourceException extends BizException {

    public NoSourceException() {
        super(409, "该医生当前时段号源已满，请选择其他时段或医生");
    }
}
