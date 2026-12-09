package com.campusoverflow.ai.domain;

import java.util.Optional;

/** AI 任务持久化端口（领域层只认接口，JPA 实现在 infrastructure）。 */
public interface AiRunRepository {

    AiRun save(AiRun run);

    Optional<AiRun> findById(long id);

    /** 幂等查重：同一幂等键（问题:版本:请求者）只建一个任务。 */
    Optional<AiRun> findByIdempotencyKey(String key);
}
