package com.campusoverflow.ai.domain;

/** 教师审核任务状态。WAITING_INFO 由 B10-3 的补充材料流程使用，B10-2 不产生。 */
public enum ReviewTaskStatus {
    OPEN,
    IN_PROGRESS,
    WAITING_INFO,
    RESOLVED,
    DISMISSED;

    public boolean isOpen() {
        return this == OPEN || this == IN_PROGRESS || this == WAITING_INFO;
    }

    public boolean isTerminal() {
        return this == RESOLVED || this == DISMISSED;
    }
}
