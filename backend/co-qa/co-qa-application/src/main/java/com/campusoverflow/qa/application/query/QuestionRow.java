package com.campusoverflow.qa.application.query;

import java.time.Instant;
import java.util.List;

/**
 * 问题读模型行。
 *
 * @param mergedInto 合并后的目标问题；非空代表本题已被合并（同时 deleted_at 非空），只用于跳转与审计
 */
public record QuestionRow(long id, long authorId, Long courseId, String title, String body, List<String> tags,
                          Long acceptedAnswerId, int score, int answerCount, int viewCount, Instant createdAt,
                          Instant updatedAt, String status, Long mergedInto) {

    /** 未合并的问题：mergedInto 恒为空。 */
    public QuestionRow(long id, long authorId, Long courseId, String title, String body, List<String> tags,
                       Long acceptedAnswerId, int score, int answerCount, int viewCount, Instant createdAt,
                       Instant updatedAt, String status) {
        this(id, authorId, courseId, title, body, tags, acceptedAnswerId, score, answerCount, viewCount,
                createdAt, updatedAt, status, null);
    }

    /** 旧调用点兼容：未携带状态时按 OPEN 处理。 */
    public QuestionRow(long id, long authorId, Long courseId, String title, String body, List<String> tags,
                       Long acceptedAnswerId, int score, int answerCount, int viewCount, Instant createdAt,
                       Instant updatedAt) {
        this(id, authorId, courseId, title, body, tags, acceptedAnswerId, score, answerCount, viewCount,
                createdAt, updatedAt, "OPEN", null);
    }
}
