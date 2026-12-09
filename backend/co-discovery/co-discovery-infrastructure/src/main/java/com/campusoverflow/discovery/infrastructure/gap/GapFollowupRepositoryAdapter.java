package com.campusoverflow.discovery.infrastructure.gap;

import com.campusoverflow.discovery.domain.gap.FollowupStatus;
import com.campusoverflow.discovery.domain.gap.GapFollowup;
import com.campusoverflow.discovery.domain.gap.GapFollowupRepository;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;

@Repository
public class GapFollowupRepositoryAdapter implements GapFollowupRepository {

    private final GapFollowupJpaRepository jpa;

    public GapFollowupRepositoryAdapter(GapFollowupJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<GapFollowup> find(long questionId) {
        return jpa.findById(questionId).map(GapFollowupRepositoryAdapter::toDomain);
    }

    @Override
    public Map<Long, GapFollowup> findByQuestionIds(Collection<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return Map.of();
        }
        return jpa.findByQuestionIdIn(questionIds).stream()
                .collect(Collectors.toMap(GapFollowupJpaEntity::getQuestionId,
                        GapFollowupRepositoryAdapter::toDomain));
    }

    @Override
    public void save(GapFollowup followup) {
        GapFollowupJpaEntity entity = jpa.findById(followup.questionId())
                .orElseGet(() -> new GapFollowupJpaEntity(followup.questionId(), followup.courseId(),
                        followup.status().name(), followup.note(), followup.handledBy(), followup.handledAt()));
        entity.setStatus(followup.status().name());
        entity.setNote(followup.note());
        entity.setHandledBy(followup.handledBy());
        entity.setHandledAt(followup.handledAt());
        jpa.save(entity);
    }

    @Override
    public void delete(long questionId) {
        if (jpa.existsById(questionId)) {
            jpa.deleteById(questionId);
        }
    }

    private static GapFollowup toDomain(GapFollowupJpaEntity entity) {
        return GapFollowup.reconstitute(entity.getQuestionId(), entity.getCourseId(),
                FollowupStatus.valueOf(entity.getStatus()), entity.getNote(), entity.getHandledBy(),
                entity.getHandledAt());
    }
}
