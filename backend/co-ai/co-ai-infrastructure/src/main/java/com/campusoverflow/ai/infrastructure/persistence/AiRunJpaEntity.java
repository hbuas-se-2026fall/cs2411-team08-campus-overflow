package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.AiRun;
import com.campusoverflow.ai.domain.AiRunStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** AI 任务持久化模型（与领域对象分离，ADR-008）。表名用 ai_ 前缀。 */
@Entity
@Table(name = "ai_run")
public class AiRunJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "question_id", nullable = false)
    private long questionId;

    @Column(name = "question_version", nullable = false)
    private long questionVersion;

    @Column(name = "course_id", nullable = false)
    private long courseId;

    @Column(name = "requester_id", nullable = false)
    private long requesterId;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 200)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AiRunJpaEntity() {
    }

    public AiRunJpaEntity(long questionId, long questionVersion, long courseId, long requesterId,
                          AiRunStatus status, String idempotencyKey, Instant createdAt) {
        this.questionId = questionId;
        this.questionVersion = questionVersion;
        this.courseId = courseId;
        this.requesterId = requesterId;
        this.status = status.name();
        this.idempotencyKey = idempotencyKey;
        this.createdAt = createdAt;
    }

    private AiRunJpaEntity(long id, long questionId, long questionVersion, long courseId, long requesterId,
                           AiRunStatus status, String idempotencyKey, Instant createdAt) {
        this(questionId, questionVersion, courseId, requesterId, status, idempotencyKey, createdAt);
        this.id = id;
    }

    public static AiRunJpaEntity from(AiRun run) {
        // id=0 表示新建（insert 后回填）；否则带 id（merge 更新状态）
        if (run.id() == 0) {
            return new AiRunJpaEntity(run.questionId(), run.questionVersion(), run.courseId(), run.requesterId(),
                    run.status(), run.idempotencyKey(), run.createdAt());
        }
        return new AiRunJpaEntity(run.id(), run.questionId(), run.questionVersion(), run.courseId(),
                run.requesterId(), run.status(), run.idempotencyKey(), run.createdAt());
    }

    public AiRun toDomain() {
        return AiRun.reconstitute(id, questionId, questionVersion, courseId, requesterId,
                AiRunStatus.valueOf(status), idempotencyKey, createdAt);
    }

    public Long getId() { return id; }
    public long getQuestionId() { return questionId; }
    public long getQuestionVersion() { return questionVersion; }
    public long getCourseId() { return courseId; }
    public long getRequesterId() { return requesterId; }
    public String getStatus() { return status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
}
