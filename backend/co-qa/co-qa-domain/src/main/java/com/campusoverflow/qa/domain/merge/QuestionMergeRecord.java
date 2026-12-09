package com.campusoverflow.qa.domain.merge;

import java.time.Instant;

/**
 * 合并留痕（对应 qa_question_merge 一行）：合并不可逆，这行记录是事后人工恢复的唯一依据。
 *
 * @param candidateId 来源候选（逻辑外键 dis_duplicate_candidate.id），管理员直接合并时为空
 */
public record QuestionMergeRecord(long sourceQuestionId, long targetQuestionId, Long candidateId,
                                  int movedAnswers, int movedComments, int movedVotes, int droppedVotes,
                                  String reason, long mergedBy, Instant createdAt) {
}
