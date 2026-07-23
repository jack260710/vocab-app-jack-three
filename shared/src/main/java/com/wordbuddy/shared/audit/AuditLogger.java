package com.wordbuddy.shared.audit;

import com.wordbuddy.shared.constant.KafkaTopics;
import com.wordbuddy.shared.constant.ServiceConstants;
import com.wordbuddy.shared.util.JsonUtils;
import com.wordbuddy.shared.util.TraceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.LocalDateTime;

/**
 * 审计日志记录器。优先发送到 Kafka；Kafka 不可用时降级到本地日志（不阻塞主流程）。
 * <p>
 * 覆盖鉴权、学习记录、奖励变更等敏感写操作的审计需求。
 */
public class AuditLogger {

    private static final Logger log = LoggerFactory.getLogger(AuditLogger.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String sourceService;

    public AuditLogger(KafkaTemplate<String, String> kafkaTemplate, String sourceService) {
        this.kafkaTemplate = kafkaTemplate;
        this.sourceService = sourceService;
    }

    public void log(AuditAction action, Long userId, String role, String targetType,
                    String targetId, boolean success, String reason) {
        log(action, userId, role, targetType, targetId, success, reason, null);
    }

    public void log(AuditAction action, Long userId, String role, String targetType,
                    String targetId, boolean success, String reason,
                    java.util.Map<String, Object> details) {
        AuditLogEvent event = AuditLogEvent.builder()
                .action(action)
                .userId(userId)
                .role(role)
                .targetType(targetType)
                .targetId(targetId)
                .sourceService(sourceService)
                .traceId(TraceContext.currentTraceId())
                .requestId(TraceContext.currentRequestId())
                .success(success)
                .reason(reason)
                .details(details)
                .occurredAt(LocalDateTime.now())
                .build();
        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(KafkaTopics.AUDIT_LOG, sourceService, JsonUtils.toJson(event));
            } else {
                log.info("[audit-no-kafka] {}", JsonUtils.toJson(event));
            }
        } catch (Exception e) {
            // 审计失败不能影响主业务，降级到本地日志
            log.error("[audit-fallback] send kafka failed, logging locally. event={}",
                    JsonUtils.toJson(event), e);
        }
    }

    public String sourceService() {
        return sourceService;
    }

    /** 便捷构造：以当前线程上下文的服务名占位。 */
    public static AuditLogger noOp(String sourceService) {
        return new AuditLogger(null, sourceService == null ? ServiceConstants.SVC_AUTH : sourceService);
    }
}
