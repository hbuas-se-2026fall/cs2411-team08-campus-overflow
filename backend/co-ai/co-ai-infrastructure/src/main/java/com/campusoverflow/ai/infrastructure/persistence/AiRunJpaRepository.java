package com.campusoverflow.ai.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface AiRunJpaRepository extends JpaRepository<AiRunJpaEntity, Long> {

    Optional<AiRunJpaEntity> findByIdempotencyKey(String key);

    List<AiRunJpaEntity> findByQuestionIdAndQuestionVersionAndRequesterIdOrderByIdAsc(
            long questionId, long questionVersion, long requesterId);

    long countByQuestionIdAndRequesterId(long questionId, long requesterId);
}
