package com.campusoverflow.discovery.application;

import java.time.Instant;
import java.util.List;

/**
 * 重复问题候选视图：带上两侧标题，页面无需再逐条回查问题。
 *
 * @param similarity 标题字二元 Jaccard（0–1，四位小数）
 * @param sharedTags 共享标签，作为「为什么判为重复」的辅助证据
 */
public record DuplicateCandidateView(long id, long courseId, long sourceQuestionId, String sourceTitle,
                                     long targetQuestionId, String targetTitle, double similarity,
                                     List<String> sharedTags, String status, Instant detectedAt,
                                     Instant handledAt) {
}
