package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.Report;
import com.campusoverflow.ai.domain.ReportReasonType;
import com.campusoverflow.ai.domain.ReportStatus;
import com.campusoverflow.ai.domain.ReportTargetType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 举报持久化模型（与领域对象分离，ADR-008）。 */
@Entity
@Table(name = "ai_report")
public class ReportJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "course_id", nullable = false)
    private long courseId;

    @Column(name = "question_id", nullable = false)
    private long questionId;

    @Column(name = "target_type", nullable = false, length = 16)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private long targetId;

    @Column(name = "reporter_id", nullable = false)
    private long reporterId;

    @Column(name = "reason_type", nullable = false, length = 32)
    private String reasonType;

    @Column(name = "detail", length = 2000)
    private String detail;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "merged_count", nullable = false)
    private int mergedCount;

    @Column(name = "review_task_id")
    private Long reviewTaskId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    protected ReportJpaEntity() {
    }

    public static ReportJpaEntity from(Report r) {
        ReportJpaEntity e = new ReportJpaEntity();
        e.id = r.id() > 0 ? r.id() : null;
        e.courseId = r.courseId();
        e.questionId = r.questionId();
        e.targetType = r.targetType().name();
        e.targetId = r.targetId();
        e.reporterId = r.reporterId();
        e.reasonType = r.reasonType().name();
        e.detail = r.detail();
        e.status = r.status().name();
        e.mergedCount = r.mergedCount();
        e.reviewTaskId = r.reviewTaskId();
        e.createdAt = r.createdAt();
        e.resolvedAt = r.resolvedAt();
        return e;
    }

    public Report toDomain() {
        return Report.reconstitute(id, courseId, questionId, ReportTargetType.valueOf(targetType), targetId,
                reporterId, ReportReasonType.valueOf(reasonType), detail, ReportStatus.valueOf(status),
                mergedCount, reviewTaskId, createdAt, resolvedAt);
    }

    public Long getId() { return id; }
    public long getCourseId() { return courseId; }
    public String getStatus() { return status; }
    public String getTargetType() { return targetType; }
    public long getTargetId() { return targetId; }
    public String getReasonType() { return reasonType; }
    public Instant getCreatedAt() { return createdAt; }
}
