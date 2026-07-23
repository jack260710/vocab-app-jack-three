package com.wordbuddy.shared.constant;

/**
 * Redis Key 前缀与 TTL 常量。Key 命名：{prefix}:{scope}:{id}。
 */
public final class RedisKeys {

    private RedisKeys() {
    }

    private static final String NAMESPACE = "wordbuddy";

    // ===== 认证 / Token =====
    /** 已登出的 access token 黑名单（值为登出时间）。 */
    public static final String TOKEN_BLACKLIST = NAMESPACE + ":auth:token:blacklist:";
    /** refresh token -> userId 映射。 */
    public static final String REFRESH_TOKEN = NAMESPACE + ":auth:refresh:";
    /** 短信验证码。 */
    public static final String SMS_CODE = NAMESPACE + ":auth:sms:code:";
    /** 登录失败计数。 */
    public static final String LOGIN_FAIL = NAMESPACE + ":auth:login:fail:";

    // ===== 幂等 =====
    /** 幂等键 -> 已存结果。覆盖学习记录、奖励变更等写操作。 */
    public static final String IDEMPOTENT = NAMESPACE + ":idem:";
    public static final long IDEMPOTENT_TTL_SECONDS = 86400L;

    // ===== 限流 =====
    public static final String RATE_LIMIT = NAMESPACE + ":ratelimit:";

    // ===== 学习记录 =====
    public static final String LEARNING_PROGRESS = NAMESPACE + ":learning:progress:";
    public static final String REVIEW_QUEUE = NAMESPACE + ":learning:review:queue:";

    // ===== 词库缓存 =====
    public static final String WORD_DETAIL = NAMESPACE + ":content:word:";
    public static final String WORD_LIST = NAMESPACE + ":content:wordlist:";

    // ===== 游戏化 =====
    public static final String USER_POINTS = NAMESPACE + ":gamify:points:";
    public static final String USER_LEVEL = NAMESPACE + ":gamify:level:";
    public static final String DAILY_CHECKIN = NAMESPACE + ":gamify:checkin:";

    // ===== 奖励 =====
    public static final String REWARD_STOCK = NAMESPACE + ":reward:stock:";
    public static final String REWARD_EXCHANGE_LOCK = NAMESPACE + ":reward:exchange:lock:";

    // ===== 分布式锁 =====
    public static final String LOCK = NAMESPACE + ":lock:";

    // ===== 限流/熔断降级缓存 =====
    public static final String SENTINEL_FLOW = NAMESPACE + ":sentinel:flow:";
}
