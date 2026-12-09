package com.campusoverflow.ai.application;

import java.time.Instant;

/**
 * B09 任务终态 → B10 审核队列的窄接口（ISP）。
 * AiRunService 只依赖它，不直接依赖审核用例；实现由 ReviewTaskService 提供。
 */
public interface ReviewTaskEnqueuer {

    /** 终审通过落 PENDING 草稿后，同事务登记 AI_DRAFT 审核任务。 */
    void enqueueDraft(long draftId, long courseId, long questionId, long runId, Instant now);

    /** 结构化拒答终态，登记 INSUFFICIENT_EVIDENCE 任务供教师知晓（无草稿）。 */
    void enqueueInsufficientEvidence(long courseId, long questionId, long runId, Instant now);
}
