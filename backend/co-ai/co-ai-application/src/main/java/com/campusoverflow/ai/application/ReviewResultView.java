package com.campusoverflow.ai.application;

/** 审核处理结果；publishedAnswerId 仅在通过并发布时非空。 */
public record ReviewResultView(
        long taskId,
        String status,
        long version,
        Long publishedAnswerId) {
}
