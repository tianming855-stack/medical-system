package com.hospital.medical.security;

/**
 * 登录身份载体：由 JWT 载荷还原而来，一次请求内只读。
 */
public class LoginUser {

    private Long userId;
    private String username;
    private String realName;
    private Role role;
    /** 业务主键：患者对应 patient.id，医生对应 doctor.id，管理员为空 */
    private Long refId;

    public LoginUser() {
    }

    public LoginUser(Long userId, String username, String realName, Role role, Long refId) {
        this.userId = userId;
        this.username = username;
        this.realName = realName;
        this.role = role;
        this.refId = refId;
    }

    /** 判断该身份是否就是指定患者本人，用于患者数据隔离 */
    public boolean isPatient(Long patientId) {
        return role == Role.PATIENT && refId != null && patientId != null
                && refId.longValue() == patientId.longValue();
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public Long getRefId() {
        return refId;
    }

    public void setRefId(Long refId) {
        this.refId = refId;
    }
}
