package com.campusoverflow.discovery.infrastructure.duplicate;

import com.campusoverflow.discovery.domain.duplicate.DuplicateCandidate;
import com.campusoverflow.discovery.domain.duplicate.DuplicateCandidateRepository;
import com.campusoverflow.discovery.domain.duplicate.DuplicateStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class DuplicateCandidateRepositoryAdapter implements DuplicateCandidateRepository {

    private static final String TAG_SEPARATOR = ",";

    private final DuplicateCandidateJpaRepository jpa;

    public DuplicateCandidateRepositoryAdapter(DuplicateCandidateJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<DuplicateCandidate> find(long courseId, long sourceQuestionId, long targetQuestionId) {
        return jpa.findByCourseIdAndSourceQuestionIdAndTargetQuestionId(courseId, sourceQuestionId,
                targetQuestionId).map(DuplicateCandidateRepositoryAdapter::toDomain);
    }

    @Override
    public Optional<DuplicateCandidate> findById(long id) {
        return jpa.findById(id).map(DuplicateCandidateRepositoryAdapter::toDomain);
    }

    @Override
    public DuplicateCandidate save(DuplicateCandidate candidate) {
        DuplicateCandidateJpaEntity entity = candidate.id() == null
                ? new DuplicateCandidateJpaEntity(candidate.courseId(), candidate.sourceQuestionId(),
                        candidate.targetQuestionId(), BigDecimal.valueOf(candidate.similarity()),
                        joinTags(candidate.sharedTags()),
                        candidate.status().name(), candidate.detectedAt())
                : jpa.findById(candidate.id()).orElseThrow();
        entity.setSimilarity(BigDecimal.valueOf(candidate.similarity()));
        entity.setSharedTags(joinTags(candidate.sharedTags()));
        entity.setStatus(candidate.status().name());
        entity.setHandledBy(candidate.handledBy());
        entity.setHandledAt(candidate.handledAt());
        return toDomain(jpa.save(entity));
    }

    @Override
    public int markMerged(long candidateId, long operatorId, Instant now) {
        return jpa.markMerged(candidateId, operatorId, now);
    }

    private static String joinTags(List<String> tags) {
        return tags.isEmpty() ? null : String.join(TAG_SEPARATOR, tags);
    }

    private static List<String> splitTags(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(TAG_SEPARATOR)).map(String::trim).filter(tag -> !tag.isEmpty()).toList();
    }

    private static DuplicateCandidate toDomain(DuplicateCandidateJpaEntity entity) {
        return DuplicateCandidate.reconstitute(entity.getId(), entity.getCourseId(), entity.getSourceQuestionId(),
                entity.getTargetQuestionId(), entity.getSimilarity().doubleValue(),
                splitTags(entity.getSharedTags()),
                DuplicateStatus.valueOf(entity.getStatus()), entity.getDetectedAt(), entity.getHandledBy(),
                entity.getHandledAt());
    }
}
