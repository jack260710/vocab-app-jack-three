package com.wordbuddy.shared.dto;

import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 审计字段基类 DTO，所有带审计列的实体/DTO 可继承。
 */
@Getter
@Setter
public class BaseAuditDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 创建人 ID。 */
    private Long createdBy;
    /** 创建时间。 */
    private LocalDateTime createdAt;
    /** 最后更新人 ID。 */
    private Long updatedBy;
    /** 最后更新时间。 */
    private LocalDateTime updatedAt;
    /** 逻辑删除标记：0 未删除，1 已删除。 */
    private Integer deleted;
    /** 数据版本号，用于乐观锁。 */
    private Integer version;
}
