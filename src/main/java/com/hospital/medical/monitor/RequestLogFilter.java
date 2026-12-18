package com.hospital.medical.monitor;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * 实验八：请求链路日志过滤器。
 *
 * <p>为每个请求生成 traceId 写入 MDC，logback pattern 里用 %X{traceId} 输出，
 * 这样一次请求在不同类里的日志可以串起来。同时按耗时与结果分级输出：</p>
 * <ul>
 *   <li>DEBUG：进入方法（只留在 debug.log，生产默认看不到，不占 IO）；</li>
 *   <li>INFO：正常完成，记录方法、URI、状态码、耗时、操作人；</li>
 *   <li>WARN：耗时超过 500ms 的慢请求，进 warn.log，便于定位性能问题；</li>
 *   <li>ERROR：抛出未捕获异常，进 error.log，带堆栈。</li>
 * </ul>
 */
@Component
@Order(1)
public class RequestLogFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLogFilter.class);

    /** 慢请求阈值（毫秒） */
    private static final long SLOW_MILLIS = 500L;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        // 静态资源与健康检查探针不记录，避免把日志写满
        return uri.startsWith("/actuator") || uri.startsWith("/files")
                || uri.startsWith("/css") || uri.startsWith("/js") || uri.endsWith(".html");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        MDC.put("traceId", traceId);
        long start = System.currentTimeMillis();
        String method = request.getMethod();
        String uri = request.getRequestURI();
        String query = request.getQueryString() == null ? "" : "?" + request.getQueryString();
        log.debug("进入 {} {}{}", method, uri, query);
        try {
            chain.doFilter(request, response);
            long cost = System.currentTimeMillis() - start;
            if (response.getStatus() >= 400) {
                // 业务异常（401/403/409/429 等）属于预期分支，记 WARN 便于统计，不污染 error.log
                log.warn("请求结束 {} {}{} status={} cost={}ms", method, uri, query, response.getStatus(), cost);
            } else if (cost >= SLOW_MILLIS) {
                log.warn("慢请求 {} {}{} status={} cost={}ms 超过 {}ms 阈值", method, uri, query,
                        response.getStatus(), cost, SLOW_MILLIS);
            } else {
                log.info("请求结束 {} {}{} status={} cost={}ms", method, uri, query, response.getStatus(), cost);
            }
        } catch (Exception ex) {
            long cost = System.currentTimeMillis() - start;
            log.error("请求异常 {} {}{} cost={}ms 原因：{}", method, uri, query, cost, ex.getMessage(), ex);
            throw ex;
        } finally {
            MDC.remove("traceId");
        }
    }
}
