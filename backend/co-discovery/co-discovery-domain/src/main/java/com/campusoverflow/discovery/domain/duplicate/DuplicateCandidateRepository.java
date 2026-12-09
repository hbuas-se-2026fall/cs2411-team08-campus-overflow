package com.campusoverflow.discovery.domain.duplicate;

import java.time.Instant;
import java.util.Optional;

public interface DuplicateCandidateRepository {

    Optional<DuplicateCandidate> find(long courseId, long sourceQuestionId, long targetQuestionId);

    Optional<DuplicateCandidate> findById(long id);

    DuplicateCandidate save(DuplicateCandidate candidate);

    /**
     * 条件更新 PENDING → MERGED（只更新状态与处置人/时间），返回受影响行数。
     *
     * <p>必须用条件更新而不是「读-改-写」：两个教师同时点合并时，只有一个能把 PENDING 改掉，
     * 另一个拿到 0 行后按已处置处理，避免后写者覆盖先写者的处置结果。
     */
    int markMerged(long candidateId, long operatorId, Instant now);
}
