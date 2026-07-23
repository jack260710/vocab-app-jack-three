package com.wordbuddy.shared.constant;

/**
 * 服务名与网关/下游 HTTP 头常量。
 */
public final class ServiceConstants {

    private ServiceConstants() {
    }

    // ===== 服务名（与 Nacos 注册、网关路由、Kafka 消费组保持一致）=====
    public static final String SVC_AUTH = "auth-service";
    public static final String SVC_LEARNING = "learning-service";
    public static final String SVC_ENGINE = "engine-service";
    public static final String SVC_CONTENT = "content-service";
    public static final String SVC_GAMIFY = "gamify-service";
    public static final String SVC_REWARD = "reward-service";
    public static final String SVC_SOCIAL = "social-service";
    public static final String SVC_ADMIN = "admin-service";
    public static final String SVC_STATS = "stats-service";
    public static final String SVC_CONFIG = "config-service";
    public static final String SVC_NOTIFY = "notify-service";
    public static final String SVC_MONITOR = "monitor-service";

    // ===== 网关 / 内部调用头 =====
    public static final String HEADER_GATEWAY = "X-Gateway";
    public static final String HEADER_GATEWAY_TIMESTAMP = "X-Gateway-Timestamp";
    public static final String HEADER_REQUEST_ID = "X-Request-Id";
    public static final String HEADER_TRACE_ID = "X-Trace-Id";
    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_ROLE = "X-User-Role";
    public static final String HEADER_CLIENT_TYPE = "X-Client-Type";
    public static final String HEADER_IDEMPOTENCY_KEY = "X-Idempotency-Key";
    public static final String HEADER_SIGNATURE = "X-Signature";
    public static final String HEADER_SIGNATURE_TS = "X-Signature-Timestamp";
    public static final String HEADER_SIGNATURE_NONCE = "X-Signature-Nonce";

    /** 标记请求经网关进入，下游可据此跳过部分签名校验。 */
    public static final String GATEWAY_FLAG = "true";
}
