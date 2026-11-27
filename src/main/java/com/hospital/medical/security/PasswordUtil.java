package com.hospital.medical.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 口令摘要工具。
 * 库里只存摘要不存明文：SHA-256(明文 + 固定盐)，比对使用常量时间比较防时序侧信道。
 * 教学环境采用固定盐以便建表脚本预置账号；生产环境应改为 BCrypt / Argon2 并每用户独立随机盐。
 */
public final class PasswordUtil {

    private static final String SALT = "hospital-salt-2026";

    private PasswordUtil() {
    }

    /** 生成摘要 */
    public static String encode(String rawPassword) {
        if (rawPassword == null) {
            throw new IllegalArgumentException("密码不能为空");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((rawPassword + SALT).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前环境不支持 SHA-256", e);
        }
    }

    /** 明文与库内摘要比对 */
    public static boolean matches(String rawPassword, String storedPassword) {
        if (rawPassword == null || storedPassword == null) {
            return false;
        }
        byte[] left = encode(rawPassword).getBytes(StandardCharsets.UTF_8);
        byte[] right = storedPassword.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(left, right);
    }
}
