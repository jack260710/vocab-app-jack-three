package com.wordbuddy.shared.constant;

/**
 * Kafka 主题常量集中定义。每个业务主题对应一个死信主题 {@code #topic + ".DLT"}。
 */
public final class KafkaTopics {

    private KafkaTopics() {
    }

    public static final String USER_EVENT = "wordbuddy.user.event";
    public static final String LEARNING_RECORD = "wordbuddy.learning.record";
    public static final String LEARNING_EVENT = "wordbuddy.learning.event";
    public static final String WORD_EVENT = "wordbuddy.word.event";
    public static final String REVIEW_TASK = "wordbuddy.review.task";
    public static final String POINTS_CHANGE = "wordbuddy.points.change";
    public static final String LEVEL_CHANGE = "wordbuddy.level.change";
    public static final String ACHIEVEMENT_EVENT = "wordbuddy.achievement.event";
    public static final String REWARD_EXCHANGE = "wordbuddy.reward.exchange";
    public static final String SOCIAL_INTERACT = "wordbuddy.social.interact";
    public static final String AUDIT_LOG = "wordbuddy.audit.log";
    public static final String NOTIFY_DISPATCH = "wordbuddy.notify.dispatch";
    public static final String STATS_AGGREGATE = "wordbuddy.stats.aggregate";

    /** 生成死信主题名。 */
    public static String dltOf(String topic) {
        return topic + ".DLT";
    }
}
