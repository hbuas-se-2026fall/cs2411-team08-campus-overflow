package com.campusoverflow.ai.domain;

/** AI 草稿审核状态。B09 只落 PENDING；APPROVED/REJECTED 由 B10 审核队列推进。 */
public enum DraftStatus {
    PENDING,
    APPROVED,
    REJECTED
}
