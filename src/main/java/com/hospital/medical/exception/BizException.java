package com.hospital.medical.exception;

/**
 * 业务异常基类。
 * 所有可预期的业务规则冲突（重复挂号、号源已满、库存不足等）都继承本类，
 * 由全局异常处理器统一转换为前端可读提示，不暴露堆栈信息。
 */
public class BizException extends RuntimeException {

    /** 业务状态码，同时作为 HTTP 状态码使用 */
    private final int code;

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
