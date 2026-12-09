package com.campusoverflow.discovery.domain.gap;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.time.Instant;
import java.util.Objects;

/**
 * 困惑点跟进记录：(questionId) 唯一，教师重复标记即覆盖，天然幂等。
 * 撤销跟进直接删除记录，避免引入 OPEN 状态与状态机复杂度。
 */
public class GapFollowup {

    private static final int NOTE_MAX_LENGTH = 200;

    private final long questionId;
    private final long courseId;
    private final FollowupStatus status;
    private final String note;
    private final long handledBy;
    private final Instant handledAt;

    private GapFollowup(long questionId, long courseId, FollowupStatus status, String note, long handledBy,
                        Instant handledAt) {
        this.questionId = questionId;
        this.courseId = courseId;
        this.status = Objects.requireNonNull(status);
        this.note = note;
        this.handledBy = handledBy;
        this.handledAt = handledAt;
    }

    public static GapFollowup mark(long questionId, long courseId, FollowupStatus status, String note,
                                   long handledBy, Instant now) {
        String normalized = normalizeNote(note);
        return new GapFollowup(questionId, courseId, status, normalized, handledBy, now);
    }

    public static GapFollowup reconstitute(long questionId, long courseId, FollowupStatus status, String note,
                                           long handledBy, Instant handledAt) {
        return new GapFollowup(questionId, courseId, status, note, handledBy, handledAt);
    }

    private static String normalizeNote(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        String trimmed = note.trim();
        if (trimmed.length() > NOTE_MAX_LENGTH) {
            throw new BusinessRuleException("DIS-1005", "跟进备注不能超过 " + NOTE_MAX_LENGTH + " 字");
        }
        return trimmed;
    }

    public long questionId() { return questionId; }
    public long courseId() { return courseId; }
    public FollowupStatus status() { return status; }
    public String note() { return note; }
    public long handledBy() { return handledBy; }
    public Instant handledAt() { return handledAt; }
}
