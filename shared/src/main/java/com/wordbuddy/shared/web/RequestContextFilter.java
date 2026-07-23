package com.wordbuddy.shared.web;

import com.wordbuddy.shared.constant.ServiceConstants;
import com.wordbuddy.shared.util.TraceContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 请求上下文过滤器（最高优先级）。
 * <p>
 * 从网关/上游头注入 traceId、requestId、userId 到 {@link TraceContext}，
 * 并把 traceId 回写到响应头，便于全链路排障。请求结束后清理 ThreadLocal。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = request.getHeader(ServiceConstants.HEADER_TRACE_ID);
        if (traceId == null || traceId.isEmpty()) {
            traceId = request.getHeader(ServiceConstants.HEADER_REQUEST_ID);
        }
        if (traceId == null || traceId.isEmpty()) {
            traceId = TraceContext.generate();
        }
        TraceContext.setTraceId(traceId);

        String requestId = request.getHeader(ServiceConstants.HEADER_REQUEST_ID);
        if (requestId != null) {
            TraceContext.setRequestId(requestId);
        }

        String userId = request.getHeader(ServiceConstants.HEADER_USER_ID);
        if (userId != null && !userId.isEmpty()) {
            try {
                TraceContext.setUserId(Long.parseLong(userId));
            } catch (NumberFormatException ignored) {
                // ignore malformed
            }
        }

        response.setHeader(ServiceConstants.HEADER_TRACE_ID, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            TraceContext.clear();
        }
    }
}
