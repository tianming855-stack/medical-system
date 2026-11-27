package com.hospital.medical.controller;

import com.hospital.medical.common.Result;
import com.hospital.medical.dto.LoginRequest;
import com.hospital.medical.dto.LoginResponse;
import com.hospital.medical.security.JwtUtil;
import com.hospital.medical.security.LoginUser;
import com.hospital.medical.service.AuthService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证入口：三类角色共用同一登录接口，靠 role 参数区分入口与数据范围。
 * 登录与注销在拦截器放行清单内（登录不需要令牌，注销需要但允许令牌已过期）。
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    @Resource
    private AuthService authService;

    @Resource
    private JwtUtil jwtUtil;

    /** 登录：校验账号口令与角色，成功后签发 JWT */
    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.login(request);
        return Result.ok("登录成功", response);
    }

    /** 注销：把当前令牌 jti 写入黑名单，令牌立即失效 */
    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        authService.logout(jwtUtil.resolveToken(request));
        return Result.ok("已退出登录", null);
    }

    /** 当前身份：供前端刷新页面后恢复登录态、按角色渲染菜单 */
    @GetMapping("/me")
    public Result<LoginUser> me() {
        return Result.ok(authService.currentUser());
    }
}
