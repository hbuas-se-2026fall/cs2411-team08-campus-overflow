package com.campusoverflow.qa.infrastructure.merge;

import com.campusoverflow.qa.application.merge.QuestionMergePort;
import com.campusoverflow.shared.domain.ConflictException;
import com.campusoverflow.shared.util.UtcTime;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 合并的批量写入实现：全部是定向 SQL，不经过 JPA 实体回写。
 *
 * <p>若用 {@code save(question)} 打合并标记，Hibernate 会整行 UPDATE，
 * 把刚重算的 score/answer_count 覆盖成加载时的旧值——这是本类独立存在的根本原因。
 */
@Repository
public class JdbcQuestionMergeAdapter implements QuestionMergePort {

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcQuestionMergeAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public int moveAnswers(long sourceQuestionId, long targetQuestionId) {
        return jdbc.update("""
                UPDATE qa_answer SET question_id = :target WHERE question_id = :source
                """, pair(sourceQuestionId, targetQuestionId));
    }

    @Override
    public int moveComments(long sourceQuestionId, long targetQuestionId) {
        // 评论统一挂在 question_id 上（含答案下的评论），改这一列即可整体迁移
        return jdbc.update("""
                UPDATE qa_comment SET question_id = :target WHERE question_id = :source
                """, pair(sourceQuestionId, targetQuestionId));
    }

    @Override
    public VoteMove moveQuestionVotes(long sourceQuestionId, long targetQuestionId, Instant now) {
        MapSqlParameterSource params = pair(sourceQuestionId, targetQuestionId);
        // 同人在两题都投过：保留目标票，丢弃源票（否则撞 uk_vote）
        int dropped = jdbc.update("""
                DELETE v FROM qa_vote v
                JOIN qa_vote keep ON keep.voter_id = v.voter_id
                                 AND keep.target_type = 'QUESTION'
                                 AND keep.target_id = :target
                WHERE v.target_type = 'QUESTION' AND v.target_id = :source
                """, params);
        int moved = jdbc.update("""
                UPDATE qa_vote SET target_id = :target, updated_at = :now
                WHERE target_type = 'QUESTION' AND target_id = :source
                """, params.addValue("now", UtcTime.toDb(now)));
        return new VoteMove(moved, dropped);
    }

    @Override
    public void addQuestionTags(long targetQuestionId, List<String> tagNames) {
        if (tagNames == null || tagNames.isEmpty()) {
            return;
        }
        MapSqlParameterSource[] batch = tagNames.stream()
                .map(tag -> new MapSqlParameterSource()
                        .addValue("questionId", targetQuestionId)
                        .addValue("tag", tag))
                .toArray(MapSqlParameterSource[]::new);
        jdbc.batchUpdate("INSERT IGNORE INTO qa_question_tag (question_id, tag) VALUES (:questionId, :tag)", batch);
    }

    @Override
    public void markMerged(long sourceQuestionId, long targetQuestionId, Instant now) {
        int updated = jdbc.update("""
                UPDATE qa_question
                   SET merged_into = :target, deleted_at = :now, status = 'DELETED',
                       updated_at = :now, version = version + 1
                 WHERE id = :source AND merged_into IS NULL
                """, pair(sourceQuestionId, targetQuestionId).addValue("now", UtcTime.toDb(now)));
        if (updated == 0) {
            throw new ConflictException("QA-1040", "该问题已被并发合并，请刷新后重试");
        }
    }

    @Override
    public void recomputeQuestionCounters(long questionId) {
        // 用当前行重算而不是增量加减：迁移与并发投票交错时增量会漂移
        jdbc.update("""
                UPDATE qa_question q
                   SET q.answer_count = (SELECT COUNT(*) FROM qa_answer a
                                          WHERE a.question_id = q.id AND a.deleted_at IS NULL),
                       q.score = (SELECT COALESCE(SUM(v.value), 0) FROM qa_vote v
                                   WHERE v.target_type = 'QUESTION' AND v.target_id = q.id)
                 WHERE q.id = :id
                """, new MapSqlParameterSource("id", questionId));
    }

    private static MapSqlParameterSource pair(long source, long target) {
        return new MapSqlParameterSource("source", source).addValue("target", target);
    }
}
