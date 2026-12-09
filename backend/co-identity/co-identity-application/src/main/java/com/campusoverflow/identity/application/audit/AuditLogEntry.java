package com.campusoverflow.identity.application.audit;

import java.time.Instant;

/** 审计条目视图：只读投影，字段与平台表 audit_log 一一对应。 */
public record AuditLogEntry(long id, String action, Long actorId, String targetType, String targetId,
                            String detail, Instant createdAt) {
}
