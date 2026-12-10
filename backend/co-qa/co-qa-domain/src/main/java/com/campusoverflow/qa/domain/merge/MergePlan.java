package com.campusoverflow.qa.domain.merge;

import java.util.List;

/**
 * 合并计划：策略校验通过后交给应用层的执行参数（纯值对象）。
 *
 * @param addedTags    需要补到目标题的源标签（目标标签优先，最多补到 5 个）
 * @param alreadyMerged 该源题此前已合并到同一目标，调用方按幂等返回、不再迁移
 */
public record MergePlan(long sourceQuestionId, long targetQuestionId, List<String> addedTags,
                        boolean alreadyMerged) {

    public MergePlan {
        addedTags = List.copyOf(addedTags);
    }

    public static MergePlan apply(long sourceQuestionId, long targetQuestionId, List<String> addedTags) {
        return new MergePlan(sourceQuestionId, targetQuestionId, addedTags, false);
    }

    public static MergePlan alreadyMerged(long sourceQuestionId, long targetQuestionId) {
        return new MergePlan(sourceQuestionId, targetQuestionId, List.of(), true);
    }
}
