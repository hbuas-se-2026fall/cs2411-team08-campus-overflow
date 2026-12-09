package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import java.time.Instant;
import java.util.Optional;

/** 审核任务聚合的持久化端口：任务本体 + 只追加动作 + 草稿修订。 */
public interface ReviewTaskRepository {

    ReviewTask save(ReviewTask task);

    Optional<ReviewTask> findById(long id);

    /** 一个草稿只产生一个审核任务（B09 submitDraft 同事务调用，需幂等）。 */
    Optional<ReviewTask> findByDraftId(long draftId);

    /** 同一 run 的同类未完成任务复用，避免重复反馈刷屏。 */
    Optional<ReviewTask> findOpenByRunAndReason(long runId, ReviewTaskReason reason);

    /** B10-3：同一来源对象（举报/已发布答案）是否已有未终结的同类任务，避免重复建单。 */
    Optional<ReviewTask> findOpenBySource(String sourceType, long sourceId, ReviewTaskReason reason);

    PageResult<ReviewTask> findQueue(ReviewTaskQuery query, PageRequest page);

    /** B10-3 超时扫描：未终结且创建时间早于 before 的任务，按 id 稳定分页。 */
    java.util.List<ReviewTask> findTimedOut(java.util.Collection<ReviewTaskStatus> openStatuses,
                                           Instant before, int offset, int limit);

    /** B10-3 提醒去重：某任务在某动作上、since 之后是否已有记录。 */
    boolean existsAction(long taskId, ReviewActionType action, Instant since);

    void record(ReviewActionRecord action);

    DraftRevision save(DraftRevision revision);
}
