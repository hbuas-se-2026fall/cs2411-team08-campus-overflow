package com.campusoverflow.qa.infrastructure.merge;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionMergeJpaRepository extends JpaRepository<QuestionMergeJpaEntity, Long> {

    Optional<QuestionMergeJpaEntity> findBySourceQuestionId(long sourceQuestionId);
}
