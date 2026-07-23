package com.wordbuddy.shared.util;

import com.wordbuddy.shared.constant.ServiceConstants;

/**
 * 线程级追踪上下文。{@code RequestContextFilter} 从网关头注入 traceId/requestId，
 * 业务代码与 {@code GlobalExceptionHandler} 通过本类读取并写入日志/响应。
 */
public final class TraceContext {

    private static final ThreadLocal<String> TRACE_ID = new ThreadLocal<>();
    private static final ThreadLocal<String> REQUEST_ID = new ThreadLocal<>();
    private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();

    private TraceContext() {
    }

    public static void setTraceId(String traceId) {
        if (traceId == null || traceId.isEmpty()) {
            traceId = generate();
        }
        TRACE_ID.set(traceId);
    }

    public static String currentTraceId() {
        String t = TRACE_ID.get();
        return t == null ? "" : t;
    }

    public static void setRequestId(String requestId) {
        REQUEST_ID.set(requestId);
    }

    public static String currentRequestId() {
        return REQUEST_ID.get();
    }

    public static void setUserId(Long userId) {
        USER_ID.set(userId);
    }

    public static Long currentUserId() {
        return USER_ID.get();
    }

    public static void clear() {
        TRACE_ID.remove();
        REQUEST_ID.remove();
        USER_ID.remove();
    }

    /** 网关未下发时生成兜底 traceId。 */
    public static String generate() {
        return java.util.UUID.randomUUID().toString().replace("-", "");
    }

    public static String headerOrDefault(String value) {
        return (value == null || value.isEmpty()) ? ServiceConstants.HEADER_TRACE_ID : value;
    }
}
