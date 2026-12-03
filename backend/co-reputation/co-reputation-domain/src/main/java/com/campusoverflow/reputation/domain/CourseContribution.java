package com.campusoverflow.reputation.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * 课程贡献流水（B07，只追加）：课程内的采纳/投票/认证等事件在记账成功后追加一行，
 * 课程排行榜由本表按时间窗求和得出，不由全局声誉反推。幂等键 (eventId, userId, reason)。
 */
public record CourseContribution(Long id, long userId, long courseId, String eventId, ReputationReason reason,
                                 int delta, Instant createdAt) {

    public CourseContribution {
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(reason);
        Objects.requireNonNull(createdAt);
    }

    public static CourseContribution of(long userId, long courseId, String eventId, ReputationReason reason,
                                        int delta, Instant now) {
        return new CourseContribution(null, userId, courseId, eventId, reason, delta, now);
    }
}
