package com.campusoverflow.discovery.infrastructure.duplicate;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DuplicateCandidateJpaRepository extends JpaRepository<DuplicateCandidateJpaEntity, Long> {

    Optional<DuplicateCandidateJpaEntity> findByCourseIdAndSourceQuestionIdAndTargetQuestionId(
            long courseId, long sourceQuestionId, long targetQuestionId);

    /** 条件更新：只有仍是 PENDING 的候选才会被改，返回 0 表示已被并发处置。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DuplicateCandidateJpaEntity c SET c.status = 'MERGED', c.handledBy = :operatorId,"
            + " c.handledAt = :now WHERE c.id = :id AND c.status = 'PENDING'")
    int markMerged(@Param("id") long id, @Param("operatorId") long operatorId, @Param("now") Instant now);
}
