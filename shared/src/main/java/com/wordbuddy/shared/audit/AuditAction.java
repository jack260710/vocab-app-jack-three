package com.wordbuddy.shared.audit;

/**
 * 审计动作枚举。覆盖鉴权、学习、奖励、社交、后台等关键写操作。
 */
public enum AuditAction {
    LOGIN,
    LOGOUT,
    REGISTER,
    PASSWORD_RESET,
    LEARNING_RECORD_CREATE,
    LEARNING_RECORD_UPDATE,
    PLAN_CHANGE,
    WORD_IMPORT,
    POINTS_AWARD,
    POINTS_DEDUCT,
    LEVEL_UP,
    ACHIEVEMENT_CLAIM,
    REWARD_EXCHANGE,
    SOCIAL_POST,
    SOCIAL_BAN,
    ADMIN_CONFIG_CHANGE,
    ADMIN_USER_OP,
    DATA_EXPORT,
    OTHER
}
