package com.campusoverflow.ai.application;

import java.time.Instant;

/** AI 任务查询视图（对接口层暴露的只读投影）。 */
public record AiRunView(
        long id,
        long questionId,
        long questionVersion,
        long courseId,
        long requesterId,
        String status,
        String idempotencyKey,
        Instant createdAt) {
}
