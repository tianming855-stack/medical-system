package com.hospital.medical.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 声明式 RBAC 拦截器：读取控制器上的 @RequireRole，校验当前角色是否有权访问。
 * 方法级注解优先于类级注解；未标注的接口默认只要求登录（认证拦截器已完成）。
 * 越权一律返回 403，并在提示中给出所需角色，便于前端引导。
 */
@Component
public class RbacInterceptor implements HandlerInterceptor {

    private final ObjectMapper objectMapper;

    public RbacInterceptor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        RequireRole require = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), RequireRole.class);
        if (require == null) {
            require = AnnotatedElementUtils.findMergedAnnotation(
                    handlerMethod.getBeanType(), RequireRole.class);
        }
        if (require == null) {
            return true;
        }
        LoginUser user = UserContext.get();
        if (user == null) {
            ResponseWriter.write(objectMapper, response, 401, "未登录或登录已过期，请先登录");
            return false;
        }
        for (Role allowed : require.value()) {
            if (allowed == user.getRole()) {
                return true;
            }
        }
        String allowedText = Arrays.stream(require.value())
                .map(Role::getLabel)
                .collect(Collectors.joining("、"));
        ResponseWriter.write(objectMapper, response, 403,
                "当前角色【" + user.getRole().getLabel() + "】无权访问该接口，仅限" + allowedText + "使用");
        return false;
    }
}
