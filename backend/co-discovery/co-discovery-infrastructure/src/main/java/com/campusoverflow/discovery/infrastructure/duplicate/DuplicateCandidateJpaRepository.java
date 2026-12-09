package com.campusoverflow.discovery.infrastructure.duplicate;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DuplicateCandidateJpaRepository extends JpaRepository<DuplicateCandidateJpaEntity, Long> {

    Optional<DuplicateCandidateJpaEntity> findByCourseIdAndSourceQuestionIdAndTargetQuestionId(
            long courseId, long sourceQuestionId, long targetQuestionId);
}
