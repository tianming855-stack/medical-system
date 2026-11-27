package com.hospital.medical.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 登录请求：账号 + 密码 + 角色。
 * 前端选择登录入口后一并提交角色，服务端二次校验，避免用医生账号从患者入口登录。
 */
public class LoginRequest {

    @NotBlank(message = "登录账号不能为空")
    private String username;

    @NotBlank(message = "登录密码不能为空")
    private String password;

    @NotBlank(message = "登录角色不能为空")
    private String role;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }
}
