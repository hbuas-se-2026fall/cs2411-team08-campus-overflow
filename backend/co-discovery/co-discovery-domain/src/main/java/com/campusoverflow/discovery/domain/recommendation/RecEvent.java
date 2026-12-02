package com.campusoverflow.discovery.domain.recommendation;

import java.time.Instant;
import java.util.Objects;

/**
 * 相似问题推荐反馈事件（B07）：曝光（EXPOSED）与点击（CLICKED）明细。
 * 无唯一约束——曝光天然重复，供 B09 语义推荐效果评估（CTR）使用。
 */
public record RecEvent(Long id, long questionId, long sourceQuestionId, Kind kind, Long actorId, Instant createdAt) {

    public enum Kind { EXPOSED, CLICKED }

    public RecEvent {
        Objects.requireNonNull(kind);
        Objects.requireNonNull(createdAt);
    }

    public static RecEvent exposed(long questionId, long sourceQuestionId, Long actorId, Instant now) {
        return new RecEvent(null, questionId, sourceQuestionId, Kind.EXPOSED, actorId, now);
    }

    public static RecEvent clicked(long questionId, long sourceQuestionId, Long actorId, Instant now) {
        return new RecEvent(null, questionId, sourceQuestionId, Kind.CLICKED, actorId, now);
    }
}
