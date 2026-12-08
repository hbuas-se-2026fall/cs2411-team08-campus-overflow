package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import java.util.Optional;

/** 审核任务聚合的持久化端口：任务本体 + 只追加动作 + 草稿修订。 */
public interface ReviewTaskRepository {

    ReviewTask save(ReviewTask task);

    Optional<ReviewTask> findById(long id);

    /** 一个草稿只产生一个审核任务（B09 submitDraft 同事务调用，需幂等）。 */
    Optional<ReviewTask> findByDraftId(long draftId);

    /** 同一 run 的同类未完成任务复用，避免重复反馈刷屏。 */
    Optional<ReviewTask> findOpenByRunAndReason(long runId, ReviewTaskReason reason);

    PageResult<ReviewTask> findQueue(ReviewTaskQuery query, PageRequest page);

    void record(ReviewActionRecord action);

    DraftRevision save(DraftRevision revision);
}
