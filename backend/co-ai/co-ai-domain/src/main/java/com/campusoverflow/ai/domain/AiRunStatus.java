package com.campusoverflow.ai.domain;

/** AI 任务执行状态。STALE（证据/问题版本过期）是独立标记，不混入本枚举。 */
public enum AiRunStatus {
    QUEUED,
    RUNNING,
    SUCCEEDED,
    INSUFFICIENT_EVIDENCE,
    FAILED,
    CANCELLED;

    /** 是否终态（不可再推进）。 */
    public boolean isTerminal() {
        return this == SUCCEEDED || this == INSUFFICIENT_EVIDENCE || this == FAILED || this == CANCELLED;
    }

    /** 是否允许从当前状态开始执行。 */
    public boolean canStart() {
        return this == QUEUED;
    }
}
