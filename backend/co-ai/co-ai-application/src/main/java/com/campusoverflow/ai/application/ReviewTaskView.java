package com.campusoverflow.ai.application;

import java.time.Instant;

/** 审核任务列表/详情的公共视图。 */
public record ReviewTaskView(
        long id,
        long courseId,
        long questionId,
        Long draftId,
        Long runId,
        String sourceType,
        Long sourceId,
        String reason,
        int priority,
        String status,
        Long assigneeId,
        long version,
        String comment,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt) {
}
