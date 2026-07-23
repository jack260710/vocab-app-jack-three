package com.wordbuddy.shared.web;

import com.wordbuddy.shared.audit.AuditAction;
import com.wordbuddy.shared.audit.AuditLogger;
import com.wordbuddy.shared.constant.ServiceConstants;
import com.wordbuddy.shared.util.TraceContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 审计过滤器：对写操作（POST/PUT/PATCH/DELETE）记录审计事件。
 * <p>
 * 命中公开路径（actuator/health）不审计。userId 取自网关透传头 {@code X-User-Id}。
 * 审计落库由 admin 服务消费 {@code wordbuddy.audit.log} 主题完成。
 */
public class AuditFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AuditFilter.class);

    private final AuditLogger auditLogger;

    public AuditFilter(AuditLogger auditLogger) {
        this.auditLogger = auditLogger;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String method = request.getMethod();
        boolean isWrite = "POST".equalsIgnoreCase(method)
                || "PUT".equalsIgnoreCase(method)
                || "PATCH".equalsIgnoreCase(method)
                || "DELETE".equalsIgnoreCase(method);
        if (!isWrite) {
            filterChain.doFilter(request, response);
            return;
        }
        long start = System.currentTimeMillis();
        Throwable error = null;
        try {
            filterChain.doFilter(request, response);
        } catch (Throwable t) {
            error = t;
            throw t;
        } finally {
            try {
                String userIdHeader = request.getHeader(ServiceConstants.HEADER_USER_ID);
                Long userId = userIdHeader == null ? null : safeLong(userIdHeader);
                AuditAction action = mapAction(method, request.getRequestURI());
                int status = response.getStatus();
                boolean success = error == null && status < 500;
                auditLogger.log(action, userId, request.getHeader(ServiceConstants.HEADER_USER_ROLE),
                        request.getRequestURI(), TraceContext.currentRequestId(),
                        success, error == null ? null : error.getMessage());
                log.debug("[audit] method={} path={} status={} cost={}ms",
                        method, request.getRequestURI(), status, System.currentTimeMillis() - start);
            } catch (Exception ignore) {
                // 审计失败不影响主流程
            }
        }
    }

    private AuditAction mapAction(String method, String path) {
        if (path == null) {
            return AuditAction.OTHER;
        }
        if (path.contains("/login")) {
            return AuditAction.LOGIN;
        }
        if (path.contains("/logout")) {
            return AuditAction.LOGOUT;
        }
        if (path.contains("/register")) {
            return AuditAction.REGISTER;
        }
        if (path.contains("/learning")) {
            return "POST".equalsIgnoreCase(method) ? AuditAction.LEARNING_RECORD_CREATE
                    : AuditAction.LEARNING_RECORD_UPDATE;
        }
        if (path.contains("/reward")) {
            return AuditAction.REWARD_EXCHANGE;
        }
        if (path.contains("/points")) {
            return AuditAction.POINTS_AWARD;
        }
        if (path.contains("/admin")) {
            return AuditAction.ADMIN_CONFIG_CHANGE;
        }
        return AuditAction.OTHER;
    }

    private Long safeLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
