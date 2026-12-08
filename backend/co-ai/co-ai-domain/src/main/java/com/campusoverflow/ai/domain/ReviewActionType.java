package com.campusoverflow.ai.domain;

/** 审核动作类型，写入 ai_review_action 只追加审计表。 */
public enum ReviewActionType {
    CLAIM,
    APPROVE,
    EDIT_AND_APPROVE,
    REJECT,
    FEEDBACK
}
