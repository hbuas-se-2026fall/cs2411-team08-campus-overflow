package com.campusoverflow.discovery.infrastructure.gap;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GapFollowupJpaRepository extends JpaRepository<GapFollowupJpaEntity, Long> {

    List<GapFollowupJpaEntity> findByQuestionIdIn(Collection<Long> questionIds);
}
