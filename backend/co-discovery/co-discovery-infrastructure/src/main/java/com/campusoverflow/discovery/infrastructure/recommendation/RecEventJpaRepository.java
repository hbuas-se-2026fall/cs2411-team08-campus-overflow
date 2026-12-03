package com.campusoverflow.discovery.infrastructure.recommendation;

import org.springframework.data.jpa.repository.JpaRepository;

interface RecEventJpaRepository extends JpaRepository<RecEventJpaEntity, Long> {
}
