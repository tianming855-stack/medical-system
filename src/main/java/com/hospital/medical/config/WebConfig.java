package com.hospital.medical.config;

import com.hospital.medical.security.JwtAuthInterceptor;
import com.hospital.medical.security.RbacInterceptor;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 根路径转发到管理后台首页，并注册两级安全拦截器。
 * 顺序：先认证（JwtAuthInterceptor）再鉴权（RbacInterceptor），
 * 认证只放行登录、注销与错误页，其余 /api/** 全部需要有效令牌。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Resource
    private JwtAuthInterceptor jwtAuthInterceptor;

    @Resource
    private RbacInterceptor rbacInterceptor;

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 一级：身份认证，未登录 / 令牌过期 / 已注销一律 401
        registry.addInterceptor(jwtAuthInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(STATIC_WHITE_LIST);

        // 二级：角色鉴权，读取 @RequireRole 判定是否越权，越权返回 403
        registry.addInterceptor(rbacInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(STATIC_WHITE_LIST);
    }

    /** 放行清单：登录入口、注销入口、静态页面与健康检查，其余一律需要令牌 */
    private static final String[] STATIC_WHITE_LIST = {
            "/", "/*.html", "/css/**", "/js/**", "/images/**", "/favicon.ico",
            "/error", "/actuator/**",
            "/api/v1/auth/login", "/api/v1/auth/logout"
    };
}
