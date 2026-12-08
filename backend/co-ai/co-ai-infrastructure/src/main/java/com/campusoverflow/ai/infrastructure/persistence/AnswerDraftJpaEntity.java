package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.AnswerDraft;
import com.campusoverflow.ai.domain.DraftStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** AI 草稿持久化模型（与领域对象分离，ADR-008）。表名用 ai_ 前缀。 */
@Entity
@Table(name = "ai_answer_draft")
public class AnswerDraftJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id", nullable = false, unique = true)
    private long runId;

    @Column(name = "question_id", nullable = false)
    private long questionId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "citations_json", nullable = false, length = 8000)
    private String citationsJson;

    @Column(name = "evidence_version", nullable = false, length = 100)
    private String evidenceVersion;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AnswerDraftJpaEntity() {
    }

    public AnswerDraftJpaEntity(long runId, long questionId, String content, String citationsJson,
                                String evidenceVersion, DraftStatus status, Instant createdAt) {
        this.runId = runId;
        this.questionId = questionId;
        this.content = content;
        this.citationsJson = citationsJson;
        this.evidenceVersion = evidenceVersion;
        this.status = status.name();
        this.createdAt = createdAt;
    }

    public static AnswerDraftJpaEntity from(AnswerDraft draft) {
        AnswerDraftJpaEntity entity = new AnswerDraftJpaEntity(draft.runId(), draft.questionId(), draft.content(),
                draft.citationsJson(), draft.evidenceVersion(), draft.status(), draft.createdAt());
        // B10-2：审核推进 APPROVED/REJECTED 时必须带 id，否则状态回写会撞 uk_ai_draft_run
        entity.id = draft.id() > 0 ? draft.id() : null;
        return entity;
    }

    public AnswerDraft toDomain() {
        return AnswerDraft.reconstitute(id, runId, questionId, content, citationsJson, evidenceVersion,
                DraftStatus.valueOf(status), createdAt);
    }

    public Long getId() { return id; }
    public long getRunId() { return runId; }
    public long getQuestionId() { return questionId; }
    public String getContent() { return content; }
    public String getCitationsJson() { return citationsJson; }
    public String getEvidenceVersion() { return evidenceVersion; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
