package com.wordbuddy.shared.api;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 通用业务结果码枚举。服务特定的错误码请使用 {@link ErrorCodeConstants}。
 */
@Getter
@AllArgsConstructor
public enum ResultCode {

    SUCCESS(200, "成功"),
    BAD_REQUEST(400, "请求参数错误"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "无访问权限"),
    NOT_FOUND(404, "资源不存在"),
    METHOD_NOT_ALLOWED(405, "请求方法不允许"),
    REQUEST_TIMEOUT(408, "请求超时"),
    CONFLICT(409, "资源冲突"),
    PAYLOAD_TOO_LARGE(413, "请求体过大"),
    TOO_MANY_REQUESTS(429, "请求过于频繁，请稍后再试"),
    INTERNAL_ERROR(500, "服务器内部错误"),
    SERVICE_UNAVAILABLE(503, "服务暂时不可用，请稍后再试"),
    GATEWAY_TIMEOUT(504, "网关超时"),

    // 业务通用错误码段 1xxxx
    BIZ_ERROR(10000, "业务处理失败"),
    PARAM_INVALID(10001, "参数校验失败"),
    DATA_NOT_FOUND(10002, "数据不存在"),
    DATA_DUPLICATED(10003, "数据已存在"),
    DATA_CONCURRENT(10004, "数据并发冲突，请重试"),

    // 幂等/限流相关 2xxxx
    IDEMPOTENT_REJECT(20001, "重复请求已被幂等拦截"),
    RATE_LIMITED(20002, "触发限流"),
    CIRCUIT_OPEN(20003, "下游服务熔断，请稍后再试"),

    // 安全相关 3xxxx
    TOKEN_INVALID(30001, "令牌无效"),
    TOKEN_EXPIRED(30002, "令牌已过期"),
    TOKEN_BLACKLISTED(30003, "令牌已登出"),
    SIGN_INVALID(30004, "请求签名校验失败"),
    PERMISSION_DENIED(30005, "权限不足");

    private final long code;
    private final String message;
}
