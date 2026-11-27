package com.hospital.medical.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 全局认证拦截器：除放行清单外的所有接口都必须携带有效令牌。
 * 校验顺序：取令牌 → 验签 → 过期判定 → 黑名单判定 → 写入请求上下文。
 * 任一步失败立即短路返回 401，业务代码不被执行。
 */
@Component
public class JwtAuthInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;

    public JwtAuthInterceptor(JwtUtil jwtUtil, ObjectMapper objectMapper) {
        this.jwtUtil = jwtUtil;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 跨域预检请求没有自定义头，直接放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String token = jwtUtil.resolveToken(request);
        try {
            if (token == null) {
                throw AuthException.unauthorized("未登录或未携带令牌，请先登录");
            }
            UserContext.set(jwtUtil.toLoginUser(token));
            return true;
        } catch (AuthException e) {
            ResponseWriter.write(objectMapper, response, e.getCode(), e.getMessage());
            return false;
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        // 线程池复用，必须清理身份，防止下一次请求串用上一个用户
        UserContext.clear();
    }
}
