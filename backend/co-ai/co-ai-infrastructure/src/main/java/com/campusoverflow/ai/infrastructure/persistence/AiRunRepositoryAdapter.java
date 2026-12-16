package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.AiRun;
import com.campusoverflow.ai.domain.AiRunRepository;
import com.campusoverflow.ai.domain.AiRunStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** AiRunRepository 的 JPA 实现。 */
@Repository
public class AiRunRepositoryAdapter implements AiRunRepository {

    private final AiRunJpaRepository jpa;

    public AiRunRepositoryAdapter(AiRunJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public AiRun save(AiRun run) {
        AiRunJpaEntity saved = jpa.saveAndFlush(AiRunJpaEntity.from(run));
        return AiRun.reconstitute(saved.getId(), saved.getQuestionId(), saved.getQuestionVersion(),
                saved.getCourseId(), saved.getRequesterId(), AiRunStatus.valueOf(saved.getStatus()),
                saved.getIdempotencyKey(), saved.getCreatedAt());
    }

    @Override
    public Optional<AiRun> findById(long id) {
        return jpa.findById(id).map(AiRunJpaEntity::toDomain);
    }

    @Override
    public Optional<AiRun> findByIdempotencyKey(String key) {
        return jpa.findByIdempotencyKey(key).map(AiRunJpaEntity::toDomain);
    }

    @Override
    public List<AiRun> findHistory(long questionId, long questionVersion, long requesterId) {
        return jpa.findByQuestionIdAndQuestionVersionAndRequesterIdOrderByIdAsc(
                questionId, questionVersion, requesterId).stream()
                .map(AiRunJpaEntity::toDomain)
                .toList();
    }

    @Override
    public long countByQuestionAndRequester(long questionId, long requesterId) {
        return jpa.countByQuestionIdAndRequesterId(questionId, requesterId);
    }

    @Override
    public List<AiRun> findRunningCreatedBefore(Instant createdBefore, int limit) {
        return jpa.findByStatusAndCreatedAtBeforeOrderByIdAsc(
                AiRunStatus.RUNNING.name(), createdBefore, PageRequest.of(0, limit)).stream()
                .map(AiRunJpaEntity::toDomain)
                .toList();
    }
}
