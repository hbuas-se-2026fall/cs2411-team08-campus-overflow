package com.campusoverflow.ai.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DraftRevisionJpaRepository extends JpaRepository<DraftRevisionJpaEntity, Long> {
}
