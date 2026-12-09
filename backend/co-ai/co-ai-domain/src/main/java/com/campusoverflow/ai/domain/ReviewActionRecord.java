package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.domain.Guard;
import java.time.Instant;

/** 审核动作只追加留痕。expectedVersion 记录操作发生时的乐观锁快照，便于审计重放。 */
public record ReviewActionRecord(
        long id,
        long taskId,
        long actorId,
        ReviewActionType action,
        String comment,
        long expectedVersion,
        Instant createdAt) {

    public static ReviewActionRecord of(long taskId, long actorId, ReviewActionType action, String comment,
                                        long expectedVersion, Instant now) {
        Guard.requireNonNull(action, "AI-4012", "审核动作");
        Guard.requireNonNull(now, "AI-4012", "动作时间");
        return new ReviewActionRecord(0, taskId, actorId, action, comment, expectedVersion, now);
    }

    public static ReviewActionRecord reconstitute(long id, long taskId, long actorId, ReviewActionType action,
                                                  String comment, long expectedVersion, Instant createdAt) {
        return new ReviewActionRecord(id, taskId, actorId, action, comment, expectedVersion, createdAt);
    }
}
