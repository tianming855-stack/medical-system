package com.hospital.medical.service;

import com.hospital.medical.dto.LoginRequest;
import com.hospital.medical.dto.LoginResponse;
import com.hospital.medical.security.LoginUser;

/**
 * 认证服务：登录校验与令牌签发、注销，以及当前身份查询。
 * 登录失败原因对外统一表述，不区分"账号不存在"与"密码错误"，避免账号枚举。
 */
public interface AuthService {

    /** 登录并签发令牌 */
    LoginResponse login(LoginRequest request);

    /** 注销当前令牌 */
    void logout(String token);

    /** 当前请求的登录身份 */
    LoginUser currentUser();
}
