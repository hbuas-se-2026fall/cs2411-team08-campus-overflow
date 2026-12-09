package com.campusoverflow.ai.domain;

/** 举报状态。重复举报直接并入主举报并增加计数，不产生独立行；终态不再参与去重合并。 */
public enum ReportStatus {
    OPEN,
    RESOLVED,
    DISMISSED;

    public boolean isTerminal() {
        return this == RESOLVED || this == DISMISSED;
    }
}
