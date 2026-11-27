package com.hospital.medical.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hospital.medical.dto.LoginRequest;
import com.hospital.medical.dto.LoginResponse;
import com.hospital.medical.entity.SysUser;
import com.hospital.medical.exception.BizException;
import com.hospital.medical.mapper.SysUserMapper;
import com.hospital.medical.security.JwtUtil;
import com.hospital.medical.security.LoginUser;
import com.hospital.medical.security.PasswordUtil;
import com.hospital.medical.security.Role;
import com.hospital.medical.security.UserContext;
import com.hospital.medical.service.AuthService;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 认证服务实现。
 * 只做三件事：校验账号口令与角色 → 组装身份 → 交给 Token 工具类签发。
 * 身份信息全部来自库表，令牌里不存放隐私字段。
 */
@Service
public class AuthServiceImpl implements AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);

    @Resource
    private SysUserMapper sysUserMapper;

    @Resource
    private JwtUtil jwtUtil;

    @Override
    public LoginResponse login(LoginRequest request) {
        Role role;
        try {
            role = Role.of(request.getRole());
        } catch (IllegalArgumentException e) {
            throw new BizException(400, e.getMessage());
        }
        SysUser user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, request.getUsername().trim()));

        // 账号不存在与密码错误统一提示，避免暴露账号是否存在
        if (user == null || !PasswordUtil.matches(request.getPassword(), user.getPassword())) {
            log.warn("登录失败：账号或密码错误，username={}", request.getUsername());
            throw new BizException(401, "账号或密码错误，请重新输入");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(403, "该账号已停用，请联系管理员");
        }
        // 角色二次校验：防止医生账号从患者入口进入，导致权限与数据范围错配
        Role actual = Role.of(user.getRole());
        if (actual != role) {
            throw new BizException(403, "该账号不是" + role.getLabel()
                    + "角色，请从" + actual.getLabel() + "入口登录");
        }

        LoginUser loginUser = new LoginUser(user.getId(), user.getUsername(),
                user.getRealName(), actual, user.getRefId());
        String token = jwtUtil.createToken(loginUser);

        LoginResponse response = new LoginResponse();
        response.setToken(token);
        response.setExpiresIn(jwtUtil.getExpireSeconds());
        response.setUserId(user.getId());
        response.setUsername(user.getUsername());
        response.setRealName(user.getRealName());
        response.setRole(actual.name());
        response.setRoleLabel(actual.getLabel());
        response.setRefId(user.getRefId());
        log.info("登录成功：username={}, role={}", user.getUsername(), actual.name());
        return response;
    }

    @Override
    public void logout(String token) {
        if (token != null) {
            jwtUtil.revoke(token);
        }
    }

    @Override
    public LoginUser currentUser() {
        LoginUser user = UserContext.get();
        if (user == null) {
            throw new BizException(401, "未登录或登录已过期，请先登录");
        }
        return user;
    }
}
