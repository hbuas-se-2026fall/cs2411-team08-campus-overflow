package com.campusoverflow.identity.application.audit;

import java.time.Instant;

/**
 * 审计查询条件。字段为 null 表示该维度不限；时间范围为闭区间 [from, to]，
 * 两个端点各自可选（只给 from 即「该时刻之后」）。
 */
public record AuditLogFilter(String action, Long actorId, String targetType, String targetId,
                             Instant from, Instant to) {

    public static AuditLogFilter empty() {
        return new AuditLogFilter(null, null, null, null, null, null);
    }
}
