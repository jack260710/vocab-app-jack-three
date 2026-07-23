package com.wordbuddy.gamify.config;

import com.wordbuddy.shared.constant.KafkaTopics;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.util.backoff.ExponentialBackOff;

import java.time.LocalDateTime;

/**
 * Kafka 配置。Loop Engineering - 重试 + DLQ：
 * DefaultErrorHandler + DeadLetterPublishingRecoverer，3 次指数退避（1s/2s/4s），
 * 耗尽后投递到 {topic}.DLT，由 {@link DltConsumer} 接管。幂等生产 + read_committed。
 */
@Slf4j
@Configuration
public class KafkaConfig {

    @Bean
    public DeadLetterPublishingRecoverer deadLetterPublishingRecoverer(
            KafkaTemplate<String, String> kafkaTemplate) {
        return new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, ex) -> new org.apache.kafka.common.TopicPartition(
                        KafkaTopics.dltOf(record.topic()),
                        record.partition() < 0 ? 0 : record.partition()));
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(DeadLetterPublishingRecoverer recoverer) {
        ExponentialBackOff backOff = new ExponentialBackOff(1000L, 2.0);
        backOff.setMaxInterval(4000L);
        backOff.setMaxElapsedTime(1000L + 2000L + 4000L);
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);
        handler.setRetryAttempts(3);
        handler.setAckAfterHandle(true);
        handler.addNotRetryableExceptions(
                org.springframework.kafka.support.serializer.DeserializationException.class,
                IllegalArgumentException.class);
        return handler;
    }

    @Bean
    @ConditionalOnMissingBean(name = "kafkaListenerContainerFactory")
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            org.springframework.kafka.core.ConsumerFactory<String, String> consumerFactory,
            DefaultErrorHandler errorHandler) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setCommonErrorHandler(errorHandler);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        factory.setConcurrency(3);
        return factory;
    }

    @Slf4j
    public static class DltConsumer {

        @KafkaListener(
                topics = {
                        KafkaTopics.POINTS_CHANGE + ".DLT",
                        KafkaTopics.LEVEL_CHANGE + ".DLT",
                        KafkaTopics.ACHIEVEMENT_EVENT + ".DLT",
                },
                groupId = "${spring.kafka.consumer.group-id}-dlt",
                containerFactory = "kafkaListenerContainerFactory")
        public void onDlt(ConsumerRecord<String, String> record, Acknowledgment ack) {
            log.error("[kafka-DLT] topic={} partition={} offset={} key={} value={} ts={}",
                    record.topic(), record.partition(), record.offset(), record.key(),
                    record.value(), LocalDateTime.now());
            // TODO: 落库死信表 + 触发告警
            ack.acknowledge();
        }
    }
}
