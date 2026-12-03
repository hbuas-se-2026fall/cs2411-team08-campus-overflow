package com.campusoverflow.qa.api;

/**
 * 回答引用（发布语言）：供 AI 知识库等上下文作证据来源的只读投影。
 * endorserId 非空表示教师已认证（B09 的 find_endorsed_answers 工具数据源）。
 */
public record AnswerRef(long id, long questionId, String body, int score, Long endorserId, boolean deleted) {
}
