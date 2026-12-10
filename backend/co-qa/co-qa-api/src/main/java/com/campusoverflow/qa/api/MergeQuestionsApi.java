package com.campusoverflow.qa.api;

/**
 * 问题合并（发布语言）：把源问题的回答、评论、投票迁移到目标问题，源问题留痕后软删。
 *
 * <p>由 discovery 的重复候选流程调用——discovery 不能直接改 {@code qa_*} 表，
 * 跨上下文只能经发布语言。因此这里只暴露「执行合并」，课程权限与候选状态由调用方判定。
 */
public interface MergeQuestionsApi {

    MergeResult merge(MergeQuestionsCommand command);

    /**
     * @param sourceQuestionId    被合并掉的源问题
     * @param targetQuestionId    保留的目标问题
     * @param actorId             操作者（教师/助教/管理员）
     * @param sourceHasOpenBounty 调用方按自己的投影判断的「源题有开放悬赏」，qa 侧只做兜底校验
     * @param candidateId         来源候选 ID（无候选、管理员直接合并时为空）
     */
    record MergeQuestionsCommand(long sourceQuestionId, long targetQuestionId, long actorId, String reason,
                                 boolean sourceHasOpenBounty, Long candidateId) {
    }

    /**
     * @param alreadyMerged 该源题此前已合并到同一目标，本次未做任何迁移，统计为首次结果
     */
    record MergeResult(long sourceQuestionId, long targetQuestionId, int movedAnswers, int movedComments,
                       int movedVotes, int droppedVotes, boolean alreadyMerged) {
    }
}
