package com.wordbuddy.auth.config;

import com.wordbuddy.shared.constant.KafkaTopics;
import com.wordbuddy.shared.util.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.util.backoff.ExponentialBackOff;

import java.time.LocalDateTime;

/**
 * Kafka 配置。
 * <p>
 * Loop Engineering - Kafka 重试 + 死信队列：
 * <ul>
 *   <li>使用 {@link DefaultErrorHandler} + {@link DeadLetterPublishingRecoverer}，
 *       对消费失败的消息按指数退避重试 3 次（1s/2s/4s）；</li>
 *   <li>重试耗尽后投递到死信主题 {@code {topic}.DLT}，由 {@link DltConsumer} 接管，避免消息丢失；</li>
 *   <li>开启幂等生产（enable.idempotence）与 read_committed 隔离级别（见 application.yml），
 *       保证 exactly-once 语义；ack-mode 为 record，单条失败不影响其它消息。</li>
 * </ul>
 */
@Slf4j
@Configuration
public class KafkaConfig {

    /**
     * 死信发布器：把失败消息投递到 {@code {originalTopic}.DLT}，分区与原 topic 一致。
     */
    @Bean
    public DeadLetterPublishingRecoverer deadLetterPublishingRecoverer(
            KafkaTemplate<String, String> kafkaTemplate) {
        return new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (ConsumerRecord<?, ?> record, Exception ex) ->
                        new TopicPartition(KafkaTopics.dltOf(record.topic()),
                                record.partition() < 0 ? 0 : record.partition()));
    }

    /**
     * 默认错误处理器：3 次指数退避重试（1s/2s/4s），超时后进入 DLT。
     */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(DeadLetterPublishingRecoverer recoverer) {
        ExponentialBackOff backOff = new ExponentialBackOff(1000L, 2.0);
        backOff.setMaxInterval(4000L);
        backOff.setMaxElapsedTime(1000L + 2000L + 4000L); // 三次重试总时长
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);
        handler.setRetryAttempts(3);
        handler.setAckAfterHandle(true);
        // 不重试的异常：参数/序列化错误直接进 DLT
        handler.addNotRetryableExceptions(org.springframework.kafka.support.serializer.DeserializationException.class,
                IllegalArgumentException.class);
        return handler;
    }

    /**
     * 并发监听容器工厂，挂载上面的错误处理器与 ack 模式。
     */
    @Bean
    @ConditionalOnMissingBean(name = "kafkaListenerContainerFactory")
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            org.springframework.kafka.core.ConsumerFactory<String, String> consumerFactory,
            DefaultErrorHandler errorHandler) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setCommonErrorHandler(errorHandler);
        factory.getContainerProperties().setAckMode(
                org.springframework.kafka.listener.ContainerProperties.AckMode.RECORD);
        factory.setConcurrency(3);
        return factory;
    }

    /**
     * 死信消费者（stub）。真实实现应：落库审计 + 告警 + 人工补偿。
     * <p>
     * 监听所有业务 topic 的 DLT；占位实现仅记录日志与计数。
     */
    @Slf4j
    public static class DltConsumer {

        @org.springframework.kafka.annotation.KafkaListener(
                topics = {
                        KafkaTopics.USER_EVENT + ".DLT",
                        KafkaTopics.LEARNING_RECORD + ".DLT",
                        KafkaTopics.AUDIT_LOG + ".DLT"
                },
                groupId = "${spring.kafka.consumer.group-id}-dlt",
                containerFactory = "kafkaListenerContainerFactory")
        public void onDlt(ConsumerRecord<String, String> record, Acknowledgment ack) {
            log.error("[kafka-DLT] topic={} partition={} offset={} key={} value={} ts={}",
                    record.topic(), record.partition(), record.offset(), record.key(),
                    record.value(), LocalDateTime.now());
            try {
                // TODO: 落库死信表 + 触发告警（钉钉/飞书 webhook）
                log.info("[kafka-DLT] dead letter persisted stub for {}", record.topic());
            } finally {
                ack.acknowledge();
            }
        }
    }
}
