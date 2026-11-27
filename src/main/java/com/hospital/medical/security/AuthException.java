package com.hospital.medical.security;

/**
 * 认证/鉴权异常，code 取 401（未登录、令牌无效或过期）或 403（越权）。
 * 由拦截器捕获并直接写出统一响应体，保证安全校验发生在业务代码之前。
 */
public class AuthException extends RuntimeException {

    private final int code;

    public AuthException(int code, String message) {
        super(message);
        this.code = code;
    }

    public static AuthException unauthorized(String message) {
        return new AuthException(401, message);
    }

    public static AuthException forbidden(String message) {
        return new AuthException(403, message);
    }

    public int getCode() {
        return code;
    }
}
