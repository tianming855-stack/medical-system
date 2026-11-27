package com.hospital.medical.security;

/**
 * 请求级身份上下文。
 * 拦截器认证通过后写入，业务层与序列化器按需读取，请求结束时必须清理，
 * 避免线程复用导致身份串号。
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    /** 可能为 null，调用方自行判空（放行接口没有身份） */
    public static LoginUser get() {
        return HOLDER.get();
    }

    /** 当前角色，未登录时返回 null */
    public static Role role() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.getRole();
    }

    public static Long patientId() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.getRefId();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
