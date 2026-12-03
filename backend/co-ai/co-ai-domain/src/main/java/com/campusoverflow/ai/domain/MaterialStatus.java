package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.domain.BusinessRuleException;

/** 课程资料版本的处理状态机。仅 READY/PUBLISHED 的来源可用于新回答。 */
public enum MaterialStatus {
    UPLOADED,
    PROCESSING,
    READY,
    PUBLISHED,
    FAILED,
    DISABLED;

    /** 是否允许开始解析。 */
    public boolean canStartProcessing() {
        return this == UPLOADED || this == FAILED;
    }

    /** 是否可作为 RAG 证据来源。 */
    public boolean isUsableAsSource() {
        return this == READY || this == PUBLISHED;
    }

    public void requireCanStartProcessing() {
        if (!canStartProcessing()) {
            throw new BusinessRuleException("AI-4002", "当前状态不允许开始处理：" + this);
        }
    }
}
