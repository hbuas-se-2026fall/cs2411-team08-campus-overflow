package com.campusoverflow.discovery.application;

/**
 * 合并结果视图：候选、方向与迁移统计。
 *
 * <p>不复用 qa 侧的 {@code MergeResult} 作为接口返回，避免发布语言直接变成 HTTP 契约——
 * 候选 ID 是 discovery 自己的概念，qa 不关心。
 *
 * @param alreadyMerged 该问题对此前已合并，本次未做迁移，统计为首次结果
 */
public record DuplicateMergeView(long candidateId, long sourceQuestionId, long targetQuestionId,
                                 int movedAnswers, int movedComments, int movedVotes, int droppedVotes,
                                 boolean alreadyMerged) {
}
