package com.campusoverflow.ai.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface AnswerDraftJpaRepository extends JpaRepository<AnswerDraftJpaEntity, Long> {

    Optional<AnswerDraftJpaEntity> findByRunId(long runId);

    List<AnswerDraftJpaEntity> findByStatus(String status);
}
