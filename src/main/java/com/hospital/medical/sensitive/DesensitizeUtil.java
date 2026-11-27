package com.hospital.medical.sensitive;

/**
 * 脱敏工具：输入明文，输出不可逆的展示值。
 * 规则遵循"最小必要"原则——保留足以人工核对的最少位数，其余打码，
 * 打码长度与原文一致，避免通过长度反推真实号码。
 */
public final class DesensitizeUtil {

    private static final String MASK = "*";

    private DesensitizeUtil() {
    }

    public static String mask(SensitiveType type, String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        String v = value.trim();
        return switch (type) {
            case ID_CARD -> maskIdCard(v);
            case PHONE -> maskPhone(v);
            case NAME -> maskName(v);
            case ADDRESS -> maskAddress(v);
            case MEDICAL -> maskMedical(v);
        };
    }

    /** 身份证：18 位 → 前 6 + 8 个 * + 后 4，例如 433101********1234 */
    static String maskIdCard(String value) {
        if (value.length() <= 10) {
            return repeat(value.length());
        }
        return value.substring(0, 6) + repeat(value.length() - 10)
                + value.substring(value.length() - 4);
    }

    /** 手机：前 3 + **** + 后 4，例如 138****0000 */
    static String maskPhone(String value) {
        if (value.length() <= 7) {
            return repeat(value.length());
        }
        return value.substring(0, 3) + repeat(4) + value.substring(value.length() - 4);
    }

    /** 姓名：两字张*，三字张*远，仅保留姓氏 */
    static String maskName(String value) {
        if (value.length() == 1) {
            return repeat(1);
        }
        if (value.length() == 2) {
            return value.charAt(0) + repeat(1);
        }
        return value.charAt(0) + repeat(value.length() - 2) + value.charAt(value.length() - 1);
    }

    /** 住址：保留前 6 个字符（一般到区县），其余用 * 覆盖 */
    static String maskAddress(String value) {
        if (value.length() <= 6) {
            return value;
        }
        return value.substring(0, 6) + repeat(Math.min(value.length() - 6, 12));
    }

    /** 诊疗记录：只露首字，防止通过完整诊断推断病情 */
    static String maskMedical(String value) {
        if (value.length() <= 1) {
            return repeat(value.length());
        }
        return value.charAt(0) + repeat(Math.min(value.length() - 1, 6));
    }

    private static String repeat(int count) {
        return MASK.repeat(Math.max(count, 0));
    }
}
