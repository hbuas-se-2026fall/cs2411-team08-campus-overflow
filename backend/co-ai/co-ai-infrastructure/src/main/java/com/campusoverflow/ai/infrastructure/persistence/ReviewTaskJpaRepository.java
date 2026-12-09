package com.campusoverflow.ai.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ReviewTaskJpaRepository extends JpaRepository<ReviewTaskJpaEntity, Long>,
        JpaSpecificationExecutor<ReviewTaskJpaEntity> {

    Optional<ReviewTaskJpaEntity> findByDraftId(Long draftId);
}
