package com.campusoverflow.ai.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface AiRunJpaRepository extends JpaRepository<AiRunJpaEntity, Long> {

    Optional<AiRunJpaEntity> findByIdempotencyKey(String key);

    List<AiRunJpaEntity> findByQuestionIdAndQuestionVersionAndRequesterIdOrderByIdAsc(
            long questionId, long questionVersion, long requesterId);

    long countByQuestionIdAndRequesterId(long questionId, long requesterId);

    /** 状态 + 创建时间截断（看门狗回收悬挂任务），按 id 升序配合 {@link Pageable} 限流。 */
    List<AiRunJpaEntity> findByStatusAndCreatedAtBeforeOrderByIdAsc(
            String status, Instant createdAt, Pageable pageable);
}
