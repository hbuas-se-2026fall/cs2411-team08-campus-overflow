package com.campusoverflow.ai.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** AI 任务持久化端口（领域层只认接口，JPA 实现在 infrastructure）。 */
public interface AiRunRepository {

    AiRun save(AiRun run);

    Optional<AiRun> findById(long id);

    /** 幂等查重：同一幂等键（问题:版本:请求者）只建一个任务。 */
    Optional<AiRun> findByIdempotencyKey(String key);

    /**
     * 同一（问题, 版本, 请求者）的历次尝试，按创建顺序升序。
     * 用于判定能否重试：只有历史全部失败/取消才放行，序号决定新幂等键的后缀。
     */
    List<AiRun> findHistory(long questionId, long questionVersion, long requesterId);

    /** 某用户在同一问题上的累计生成次数（跨版本），用于「每个问题前 N 次免费」计费判定。 */
    long countByQuestionAndRequester(long questionId, long requesterId);

    /**
     * 看门狗回收用：{@code RUNNING} 且创建时间早于 {@code createdBefore} 的任务，按 id 升序，最多 {@code limit} 条。
     * 调用方需保证 {@code createdBefore} 由同一时钟推出，避免与业务时间口径漂移。
     */
    List<AiRun> findRunningCreatedBefore(Instant createdBefore, int limit);
}
