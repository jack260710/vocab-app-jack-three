package com.wordbuddy.shared.constant;

/**
 * 安全相关常量：JWT 头、令牌类型、敏感字段、白名单等。
 */
public final class SecurityConstants {

    private SecurityConstants() {
    }

    // ===== JWT =====
    public static final String JWT_HEADER = "Authorization";
    public static final String JWT_PREFIX = "Bearer ";
    public static final String JWT_CLAIM_USER_ID = "uid";
    public static final String JWT_CLAIM_ROLE = "role";
    public static final String JWT_CLAIM_CLIENT = "client";
    public static final String JWT_CLAIM_TOKEN_TYPE = "ttype";
    public static final String TOKEN_TYPE_ACCESS = "access";
    public static final String TOKEN_TYPE_REFRESH = "refresh";

    /** Access token 有效期：15 分钟（毫秒）。 */
    public static final long ACCESS_TOKEN_TTL_MS = 15L * 60L * 1000L;
    /** Refresh token 有效期：7 天（毫秒）。 */
    public static final long REFRESH_TOKEN_TTL_MS = 7L * 24L * 60L * 60L * 1000L;
    /** HMAC 签名算法：HS256。 */
    public static final String JWT_ALG = "HS256";

    // ===== 敏感 PII 字段（AES-256-GCM 加密存储）=====
    public static final String PII_PHONE = "phone";
    public static final String PII_EMAIL = "email";
    public static final String PII_REAL_NAME = "realName";

    // ===== 白名单路径（不走认证/签名）=====
    public static final String[] PUBLIC_PATHS = {
            "/actuator/**",
            "/health/**",
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/refresh",
            "/api/auth/sms/code"
    };

    // ===== 环境变量名 =====
    public static final String ENV_JWT_SECRET = "JWT_SECRET";
    public static final String ENV_AES_KEY = "AES_KEY";
    public static final String ENV_HMAC_SECRET = "HMAC_SECRET";
    public static final String ENV_BCRYPT_PEPPER = "BCRYPT_PEPPER";

    /** HMAC 签名时间戳允许的最大偏移（秒），防重放。 */
    public static final long SIGN_MAX_SKEW_SECONDS = 300L;
}
