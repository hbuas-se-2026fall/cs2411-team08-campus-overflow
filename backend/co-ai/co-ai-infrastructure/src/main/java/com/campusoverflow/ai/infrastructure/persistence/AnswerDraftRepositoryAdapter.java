package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.AnswerDraft;
import com.campusoverflow.ai.domain.AnswerDraftRepository;
import com.campusoverflow.ai.domain.DraftStatus;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** AnswerDraftRepository 的 JPA 实现。 */
@Repository
public class AnswerDraftRepositoryAdapter implements AnswerDraftRepository {

    private final AnswerDraftJpaRepository jpa;

    public AnswerDraftRepositoryAdapter(AnswerDraftJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public AnswerDraft save(AnswerDraft draft) {
        AnswerDraftJpaEntity saved = jpa.saveAndFlush(AnswerDraftJpaEntity.from(draft));
        return AnswerDraft.reconstitute(saved.getId(), saved.getRunId(), saved.getQuestionId(), saved.getContent(),
                saved.getCitationsJson(), saved.getEvidenceVersion(), DraftStatus.valueOf(saved.getStatus()),
                saved.getCreatedAt());
    }

    @Override
    public Optional<AnswerDraft> findById(long id) {
        return jpa.findById(id).map(AnswerDraftJpaEntity::toDomain);
    }

    @Override
    public Optional<AnswerDraft> findByRunId(long runId) {
        return jpa.findByRunId(runId).map(AnswerDraftJpaEntity::toDomain);
    }
}
