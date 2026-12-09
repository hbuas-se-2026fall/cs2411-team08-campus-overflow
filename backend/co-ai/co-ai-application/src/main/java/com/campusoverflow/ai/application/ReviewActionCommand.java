package com.campusoverflow.ai.application;

import com.campusoverflow.ai.domain.ReviewActionType;

/** 审核处理命令。expectedVersion 是乐观锁快照；revisedContent 为空表示不修订原文直接发布。 */
public record ReviewActionCommand(
        ReviewActionType action,
        long expectedVersion,
        String revisedContent,
        String comment) {
}
