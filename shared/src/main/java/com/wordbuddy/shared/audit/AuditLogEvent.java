package com.wordbuddy.shared.audit;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 审计日志事件。由 {@link AuditLogger} 发送到 Kafka {@code wordbuddy.audit.log} 主题，
 * 同时落库到 admin 服务的审计表。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditLogEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 雪花 ID。 */
    private Long id;
    /** 动作类型。 */
    private AuditAction action;
    /** 操作人 ID。 */
    private Long userId;
    /** 操作人角色。 */
    private String role;
    /** 目标对象类型，如 user/word/reward。 */
    private String targetType;
    /** 目标对象 ID。 */
    private String targetId;
    /** 来源服务名。 */
    private String sourceService;
    /** 客户端类型：android/ios/web/admin。 */
    private String clientType;
    /** 来源 IP。 */
    private String ip;
    /** 追踪 ID。 */
    private String traceId;
    /** 请求 ID。 */
    private String requestId;
    /** 是否成功。 */
    private Boolean success;
    /** 失败原因。 */
    private String reason;
    /** 附加详情（变更前后值等）。 */
    private Map<String, Object> details;
    /** 发生时间。 */
    private LocalDateTime occurredAt;
}
