package com.hospital.medical.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hospital.medical.common.Result;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;

/**
 * 拦截器内直接写出统一响应体。
 * 安全校验失败不进入控制器，因此不依赖 @RestControllerAdvice，避免异常被业务处理链吞掉。
 */
final class ResponseWriter {

    private ResponseWriter() {
    }

    static void write(ObjectMapper mapper, HttpServletResponse response, int code, String message) {
        response.setStatus(code);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        try {
            mapper.writeValue(response.getWriter(), Result.fail(code, message));
        } catch (IOException e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }
}
