package com.campusoverflow.qa.application.query;

import java.time.Instant;
import java.util.List;

/**
 * 问题详情视图。
 *
 * @param mergedIntoQuestionId 本题已被合并时指向保留的目标问题（详情仍可读，供前端提示并跳转）
 */
public record QuestionDetailView(long id, String title, String body, String bodyHtml, List<String> tags,
                                 CourseRefView course, AuthorView author, int score, int answerCount, int viewCount,
                                 Long acceptedAnswerId, int myVote, Instant createdAt, Instant updatedAt,
                                 PermissionsView permissions, List<CommentView> comments, List<AnswerView> answers,
                                 String status, boolean canReview, boolean canEndorse,
                                 Long mergedIntoQuestionId) {
}
