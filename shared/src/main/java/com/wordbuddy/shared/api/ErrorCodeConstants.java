package com.wordbuddy.shared.api;

/**
 * 错误码常量集中定义。
 * <p>
 * 命名约定：{MODULE}_{SCENARIO}，取值按模块分段，避免冲突：
 * <ul>
 *   <li>AUTH 31xxx</li>
 *   <li>LEARNING 32xxx</li>
 *   <li>ENGINE 33xxx</li>
 *   <li>CONTENT 34xxx</li>
 *   <li>GAMIFY 35xxx</li>
 *   <li>REWARD 36xxx</li>
 *   <li>SOCIAL 37xxx</li>
 *   <li>ADMIN 38xxx</li>
 *   <li>STATS 39xxx</li>
 *   <li>NOTIFY 40xxx</li>
 * </ul>
 */
public final class ErrorCodeConstants {

    private ErrorCodeConstants() {
    }

    // ===== AUTH 31xxx =====
    public static final long AUTH_USER_NOT_FOUND = 31001L;
    public static final long AUTH_PASSWORD_MISMATCH = 31002L;
    public static final long AUTH_ACCOUNT_LOCKED = 31003L;
    public static final long AUTH_ACCOUNT_DISABLED = 31004L;
    public static final long AUTH_PHONE_EXIST = 31005L;
    public static final long AUTH_CODE_INVALID = 31006L;
    public static final long AUTH_CODE_EXPIRED = 31007L;

    // ===== LEARNING 32xxx =====
    public static final long LEARNING_RECORD_DUPLICATED = 32001L;
    public static final long LEARNING_WORD_NOT_FOUND = 32002L;
    public static final long LEARNING_PLAN_INVALID = 32003L;

    // ===== ENGINE 33xxx =====
    public static final long ENGINE_STRATEGY_NOT_FOUND = 33001L;
    public static final long ENGINE_QUEUE_FULL = 33002L;

    // ===== CONTENT 34xxx =====
    public static final long CONTENT_WORD_NOT_FOUND = 34001L;
    public static final long CONTENT_DICT_NOT_FOUND = 34002L;

    // ===== GAMIFY 35xxx =====
    public static final long GAMIFY_LEVEL_INVALID = 35001L;
    public static final long GAMIFY_ACHIEVEMENT_CLAIMED = 35002L;

    // ===== REWARD 36xxx =====
    public static final long REWARD_OUT_OF_STOCK = 36001L;
    public static final long REWARD_INSUFFICIENT_POINTS = 36002L;
    public static final long REWARD_EXCHANGE_DUPLICATED = 36003L;

    // ===== SOCIAL 37xxx =====
    public static final long SOCIAL_GROUP_FULL = 37001L;
    public static final long SOCIAL_BANNED = 37002L;

    // ===== ADMIN 38xxx =====
    public static final long ADMIN_OP_FORBIDDEN = 38001L;

    // ===== STATS 39xxx =====
    public static final long STATS_AGGREGATE_PENDING = 39001L;

    // ===== NOTIFY 40xxx =====
    public static final long NOTIFY_CHANNEL_UNAVAILABLE = 40001L;
    public static final long NOTIFY_TEMPLATE_MISSING = 40002L;
}
