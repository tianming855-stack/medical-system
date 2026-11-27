package com.hospital.medical.security;

/**
 * 系统角色枚举。
 * 三类角色与 sys_user.role 字段一一对应，字符串形式直接写入 JWT 载荷，
 * 拦截器据此完成 RBAC 判定，避免把权限判断散落在各控制器里。
 */
public enum Role {

    /** 患者：只能查看与维护本人的医疗数据 */
    PATIENT("患者"),
    /** 医生：可查看本人接诊范围内的患者信息 */
    DOCTOR("医生"),
    /** 管理员：维护基础数据，可查看完整信息用于业务办理 */
    ADMIN("管理员");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 容错解析，非法角色值抛参数异常，由登录接口转为友好提示 */
    public static Role of(String value) {
        if (value == null) {
            throw new IllegalArgumentException("角色不能为空");
        }
        try {
            return Role.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("角色取值只能是 PATIENT、DOCTOR、ADMIN");
        }
    }
}
