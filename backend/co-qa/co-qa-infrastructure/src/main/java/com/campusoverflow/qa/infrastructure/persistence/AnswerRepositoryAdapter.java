package com.campusoverflow.qa.infrastructure.persistence;

import com.campusoverflow.qa.domain.Answer;
import com.campusoverflow.qa.domain.AnswerRepository;
import com.campusoverflow.qa.domain.AnswerSource;
import com.campusoverflow.qa.domain.MarkdownBody;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class AnswerRepositoryAdapter implements AnswerRepository {

    private final AnswerJpaRepository jpa;

    public AnswerRepositoryAdapter(AnswerJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Answer> findById(long id) {
        return jpa.findById(id).map(e -> Answer.reconstitute(e.getId(), e.getQuestionId(), e.getAuthorId(),
                new MarkdownBody(e.getBody()), sourceOf(e), e.getScore(), e.getEndorsedBy(), e.getCreatedAt(),
                e.getUpdatedAt(), e.getDeletedAt(), e.isModerationHidden(), e.getModerationHiddenAt(),
                e.getModerationHiddenBy() == null ? 0 : e.getModerationHiddenBy(), e.getModerationReason(),
                e.getVersion()));
    }

    @Override
    public Answer save(Answer a) {
        AnswerJpaEntity e = a.id() == null
                ? new AnswerJpaEntity(a.questionId(), a.authorId(), a.createdAt())
                : jpa.findById(a.id()).orElseThrow();
        e.setBody(a.body().value());
        e.setSource(a.source().name());
        e.setEndorsedBy(a.endorsedBy());
        e.setUpdatedAt(a.updatedAt());
        e.setDeletedAt(a.deletedAt());
        e.setModerationHidden(a.isModerationHidden());
        e.setModerationHiddenAt(a.moderationHiddenAt());
        e.setModerationHiddenBy(a.moderationHiddenBy() == 0 ? null : a.moderationHiddenBy());
        e.setModerationReason(a.moderationReason());
        AnswerJpaEntity saved = jpa.save(e);
        if (a.id() == null) {
            a.assignId(saved.getId());
        }
        return a;
    }

    @Override
    public void adjustScore(long answerId, int delta) {
        jpa.adjustScore(answerId, delta);
    }

    private static AnswerSource sourceOf(AnswerJpaEntity e) {
        return e.getSource() == null ? AnswerSource.HUMAN : AnswerSource.valueOf(e.getSource());
    }
}
