package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.ReviewTask;
import com.campusoverflow.ai.domain.ReviewTaskReason;
import com.campusoverflow.ai.domain.ReviewTaskStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 审核任务持久化模型（与领域对象分离，ADR-008）。 */
@Entity
@Table(name = "ai_review_task")
public class ReviewTaskJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "course_id", nullable = false)
    private long courseId;

    @Column(name = "question_id", nullable = false)
    private long questionId;

    @Column(name = "draft_id")
    private Long draftId;

    @Column(name = "run_id")
    private Long runId;

    @Column(nullable = false, length = 32)
    private String reason;

    @Column(nullable = false)
    private int priority;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "assignee_id")
    private Long assigneeId;

    @Column(nullable = false)
    private long version;

    @Column(name = "`comment`", length = 2000)
    private String comment;

    @Column(name = "source_type", length = 16)
    private String sourceType;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    protected ReviewTaskJpaEntity() {
    }

    public static ReviewTaskJpaEntity from(ReviewTask t) {
        ReviewTaskJpaEntity e = new ReviewTaskJpaEntity();
        // id<=0 表示新建；否则必须带 id，状态回写不能变成重复 INSERT
        e.id = t.id() > 0 ? t.id() : null;
        e.courseId = t.courseId();
        e.questionId = t.questionId();
        e.draftId = t.draftId();
        e.runId = t.runId();
        e.reason = t.reason().name();
        e.priority = t.priority();
        e.status = t.status().name();
        e.assigneeId = t.assigneeId();
        e.version = t.version();
        e.comment = t.comment();
        e.sourceType = t.sourceType();
        e.sourceId = t.sourceId();
        e.createdAt = t.createdAt();
        e.updatedAt = t.updatedAt();
        e.resolvedAt = t.resolvedAt();
        return e;
    }

    public ReviewTask toDomain() {
        return ReviewTask.reconstitute(id, courseId, questionId, draftId, runId,
                ReviewTaskReason.valueOf(reason), priority, ReviewTaskStatus.valueOf(status), assigneeId,
                version, comment, sourceType, sourceId, createdAt, updatedAt, resolvedAt);
    }

    public Long getId() { return id; }
    public long getCourseId() { return courseId; }
    public long getQuestionId() { return questionId; }
    public Long getDraftId() { return draftId; }
    public Long getRunId() { return runId; }
    public String getReason() { return reason; }
    public int getPriority() { return priority; }
    public String getStatus() { return status; }
    public Long getAssigneeId() { return assigneeId; }
    public long getVersion() { return version; }
    public String getComment() { return comment; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getResolvedAt() { return resolvedAt; }
}
