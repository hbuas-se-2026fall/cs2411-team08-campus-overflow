package com.campusoverflow.discovery.infrastructure.gap;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 困惑点跟进记录，主键即 question_id（一题一条，覆盖写）。 */
@Entity
@Table(name = "dis_gap_followup")
public class GapFollowupJpaEntity {

    @Id
    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "course_id", nullable = false)
    private long courseId;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(length = 200)
    private String note;

    @Column(name = "handled_by", nullable = false)
    private long handledBy;

    @Column(name = "handled_at", nullable = false)
    private Instant handledAt;

    protected GapFollowupJpaEntity() {
    }

    public GapFollowupJpaEntity(long questionId, long courseId, String status, String note, long handledBy,
                                Instant handledAt) {
        this.questionId = questionId;
        this.courseId = courseId;
        this.status = status;
        this.note = note;
        this.handledBy = handledBy;
        this.handledAt = handledAt;
    }

    public Long getQuestionId() { return questionId; }
    public long getCourseId() { return courseId; }
    public String getStatus() { return status; }
    public String getNote() { return note; }
    public long getHandledBy() { return handledBy; }
    public Instant getHandledAt() { return handledAt; }

    public void setStatus(String status) { this.status = status; }
    public void setNote(String note) { this.note = note; }
    public void setHandledBy(long handledBy) { this.handledBy = handledBy; }
    public void setHandledAt(Instant handledAt) { this.handledAt = handledAt; }
}
