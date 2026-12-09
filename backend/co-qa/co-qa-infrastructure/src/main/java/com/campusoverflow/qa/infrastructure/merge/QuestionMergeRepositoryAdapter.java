package com.campusoverflow.qa.infrastructure.merge;

import com.campusoverflow.qa.domain.merge.QuestionMergeRecord;
import com.campusoverflow.qa.domain.merge.QuestionMergeRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class QuestionMergeRepositoryAdapter implements QuestionMergeRepository {

    private final QuestionMergeJpaRepository jpa;

    public QuestionMergeRepositoryAdapter(QuestionMergeJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<QuestionMergeRecord> findBySourceQuestion(long sourceQuestionId) {
        return jpa.findBySourceQuestionId(sourceQuestionId).map(QuestionMergeRepositoryAdapter::toDomain);
    }

    @Override
    public void save(QuestionMergeRecord r) {
        jpa.save(new QuestionMergeJpaEntity(r.sourceQuestionId(), r.targetQuestionId(), r.candidateId(),
                r.movedAnswers(), r.movedComments(), r.movedVotes(), r.droppedVotes(), r.reason(),
                r.mergedBy(), r.createdAt()));
    }

    private static QuestionMergeRecord toDomain(QuestionMergeJpaEntity e) {
        return new QuestionMergeRecord(e.getSourceQuestionId(), e.getTargetQuestionId(), e.getCandidateId(),
                e.getMovedAnswers(), e.getMovedComments(), e.getMovedVotes(), e.getDroppedVotes(),
                e.getReason(), e.getMergedBy(), e.getCreatedAt());
    }
}
