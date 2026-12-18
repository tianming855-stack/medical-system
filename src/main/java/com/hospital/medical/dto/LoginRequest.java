package com.hospital.medical.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 登录请求：账号 + 密码 + 角色。
 * 前端选择登录入口后一并提交角色，服务端二次校验，避免用医生账号从患者入口登录。
 * 实验八：补充长度上限，超长输入在参数校验阶段就被拦下（400），
 * 不会走到数据库查询，也不会被误判成"账号或密码错误"。
 */
public class LoginRequest {

    @NotBlank(message = "登录账号不能为空")
    @Size(max = 32, message = "登录账号长度不能超过 32 个字符")
    private String username;

    @NotBlank(message = "登录密码不能为空")
    @Size(max = 64, message = "登录密码长度不能超过 64 个字符")
    private String password;

    @NotBlank(message = "登录角色不能为空")
    @Size(max = 16, message = "登录角色不合法")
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
