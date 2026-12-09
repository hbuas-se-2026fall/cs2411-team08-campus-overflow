package com.campusoverflow.ai.application;

/** 审核详情：任务本体 + 草稿正文/引用/证据版本（仅课程审核者可见）。 */
public record ReviewTaskDetailView(
        ReviewTaskView task,
        String draftContent,
        String citationsJson,
        String evidenceVersion,
        String draftStatus) {
}
