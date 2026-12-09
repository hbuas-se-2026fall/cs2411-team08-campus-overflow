package com.campusoverflow.ai.infrastructure.persistence;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewActionJpaRepository extends JpaRepository<ReviewActionJpaEntity, Long> {

    /** B10-3 提醒去重：某任务某动作在 since 之后是否已有记录。 */
    boolean existsByTaskIdAndActionAndCreatedAtAfter(long taskId, String action, Instant since);
}
