package com.campusoverflow.ai.infrastructure.persistence;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DraftRevisionJpaRepository extends JpaRepository<DraftRevisionJpaEntity, Long> {

    List<DraftRevisionJpaEntity> findByDraftIdIn(Collection<Long> draftIds);
}
