package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.DraftRevision;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 草稿修订留痕。正文用 MEDIUMTEXT，兼容 utf8mb4 下长 Markdown。 */
@Entity
@Table(name = "ai_draft_revision")
public class DraftRevisionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "draft_id", nullable = false)
    private long draftId;

    @Column(name = "reviewer_id", nullable = false)
    private long reviewerId;

    @Column(name = "original_content", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String originalContent;

    @Column(name = "revised_content", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String revisedContent;

    @Column(name = "published_answer_id")
    private Long publishedAnswerId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected DraftRevisionJpaEntity() {
    }

    public static DraftRevisionJpaEntity from(DraftRevision r) {
        DraftRevisionJpaEntity e = new DraftRevisionJpaEntity();
        e.id = r.id() > 0 ? r.id() : null;
        e.draftId = r.draftId();
        e.reviewerId = r.reviewerId();
        e.originalContent = r.originalContent();
        e.revisedContent = r.revisedContent();
        e.publishedAnswerId = r.publishedAnswerId();
        e.createdAt = r.createdAt();
        return e;
    }

    public DraftRevision toDomain() {
        return DraftRevision.reconstitute(id, draftId, reviewerId, originalContent, revisedContent,
                publishedAnswerId, createdAt);
    }

    public Long getId() { return id; }
}
