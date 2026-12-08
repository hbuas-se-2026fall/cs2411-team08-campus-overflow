package com.campusoverflow.ai.domain;

/** 审核任务产生的原因。B10-2 产生前三者；SOURCE_INVALID / REPORT 由 B10-3 使用。 */
public enum ReviewTaskReason {
    AI_DRAFT(10),
    INSUFFICIENT_EVIDENCE(5),
    AI_FEEDBACK(1),
    SOURCE_INVALID(20),
    REPORT(15);

    private final int defaultPriority;

    ReviewTaskReason(int defaultPriority) {
        this.defaultPriority = defaultPriority;
    }

    public int defaultPriority() {
        return defaultPriority;
    }

    /** 只有 AI 草稿任务可以发布正式回答；其余任务只能关闭/留痕。 */
    public boolean canPublishAnswer() {
        return this == AI_DRAFT;
    }

    /** 驳回后的终态：草稿任务视为已处理，其余任务视为无需处理。 */
    public ReviewTaskStatus rejectedStatus() {
        return this == AI_DRAFT ? ReviewTaskStatus.RESOLVED : ReviewTaskStatus.DISMISSED;
    }
}
