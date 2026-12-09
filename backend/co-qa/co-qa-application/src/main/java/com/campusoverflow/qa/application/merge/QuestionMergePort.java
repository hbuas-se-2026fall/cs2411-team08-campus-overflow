package com.campusoverflow.qa.application.merge;

import java.time.Instant;
import java.util.List;

/**
 * 合并的批量写入端口：回答/评论/投票迁移、标签补位、合并标记与计数重算。
 *
 * <p>与领域仓储分开的原因：这些操作都是整表范围的多行 SQL，
 * 用「逐聚合 save」既慢又会在 JPA 全列更新时覆盖重算过的计数器。
 */
public interface QuestionMergePort {

    int moveAnswers(long sourceQuestionId, long targetQuestionId);

    int moveComments(long sourceQuestionId, long targetQuestionId);

    /** 问题票迁移：同人在目标题已有票时丢弃源票（计入 {@link VoteMove#dropped()}）。 */
    VoteMove moveQuestionVotes(long sourceQuestionId, long targetQuestionId, Instant now);

    /** 把源题独有的标签补到目标题（目标标签优先，上限由策略保证）。 */
    void addQuestionTags(long targetQuestionId, List<String> tagNames);

    /** 写 merged_into / deleted_at / status=DELETED；条件更新失败说明被并发合并（QA-1040）。 */
    void markMerged(long sourceQuestionId, long targetQuestionId, Instant now);

    /** 按当前行重算 answer_count 与 score，避免增量漂移。 */
    void recomputeQuestionCounters(long questionId);

    record VoteMove(int moved, int dropped) {
    }
}
