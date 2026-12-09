package com.campusoverflow.ai.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ReportJpaRepository extends JpaRepository<ReportJpaEntity, Long>,
        JpaSpecificationExecutor<ReportJpaEntity> {

    Optional<ReportJpaEntity> findByReviewTaskId(long reviewTaskId);

    /** 去重合并：同目标+原因、OPEN、创建时间晚于 since，取最新一条。 */
    List<ReportJpaEntity> findByTargetTypeAndTargetIdAndReasonTypeAndStatusAndCreatedAtAfterOrderByIdDesc(
            String targetType, long targetId, String reasonType, String status, Instant since);
}
