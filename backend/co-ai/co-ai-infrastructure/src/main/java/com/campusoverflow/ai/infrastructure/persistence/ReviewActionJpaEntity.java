package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.ReviewActionRecord;
import com.campusoverflow.ai.domain.ReviewActionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 审核动作只追加留痕。 */
@Entity
@Table(name = "ai_review_action")
public class ReviewActionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_id", nullable = false)
    private long taskId;

    @Column(name = "actor_id", nullable = false)
    private long actorId;

    @Column(nullable = false, length = 32)
    private String action;

    @Column(name = "`comment`", length = 2000)
    private String comment;

    @Column(name = "expected_version", nullable = false)
    private long expectedVersion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReviewActionJpaEntity() {
    }

    public static ReviewActionJpaEntity from(ReviewActionRecord a) {
        ReviewActionJpaEntity e = new ReviewActionJpaEntity();
        e.taskId = a.taskId();
        e.actorId = a.actorId();
        e.action = a.action().name();
        e.comment = a.comment();
        e.expectedVersion = a.expectedVersion();
        e.createdAt = a.createdAt();
        return e;
    }

    public ReviewActionRecord toDomain() {
        return ReviewActionRecord.reconstitute(id, taskId, actorId, ReviewActionType.valueOf(action), comment,
                expectedVersion, createdAt);
    }

    public Long getId() { return id; }
}
