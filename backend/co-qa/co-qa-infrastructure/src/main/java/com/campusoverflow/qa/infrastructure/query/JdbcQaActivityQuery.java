package com.campusoverflow.qa.infrastructure.query;

import com.campusoverflow.qa.api.QaActivityApi;
import com.campusoverflow.shared.util.UtcTime;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 课程问答活动统计（教学周报数据源）。
 *
 * <p>只做读聚合，直接把 qa_* 表换算成发布语言 {@link QaActivityApi.CourseActivity}，
 * 已软删除与治理隐藏的内容不计入，与 {@link JdbcQaReadModel} 的可见性口径一致。
 */
@Repository
public class JdbcQaActivityQuery implements QaActivityApi {

    private static final int TOP_TAG_LIMIT = 5;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcQaActivityQuery(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public CourseActivity activity(long courseId, Instant from, Instant to) {
        MapSqlParameterSource window = new MapSqlParameterSource()
                .addValue("courseId", courseId)
                .addValue("from", UtcTime.toDb(from))
                .addValue("to", UtcTime.toDb(to));
        long newQuestions = count("""
                SELECT COUNT(*) FROM qa_question q
                WHERE q.course_id = :courseId AND q.deleted_at IS NULL AND q.moderation_hidden = 0
                  AND q.created_at >= :from AND q.created_at < :to
                """, window);
        long newAnswers = count("""
                SELECT COUNT(*) FROM qa_answer a JOIN qa_question q ON q.id = a.question_id
                WHERE q.course_id = :courseId AND q.deleted_at IS NULL AND q.moderation_hidden = 0
                  AND a.deleted_at IS NULL AND a.moderation_hidden = 0
                  AND a.created_at >= :from AND a.created_at < :to
                """, window);
        long acceptedAnswers = count("""
                SELECT COUNT(*) FROM qa_answer a JOIN qa_question q ON q.id = a.question_id
                WHERE q.course_id = :courseId AND q.deleted_at IS NULL AND q.moderation_hidden = 0
                  AND a.deleted_at IS NULL AND a.moderation_hidden = 0
                  AND a.created_at >= :from AND a.created_at < :to
                  AND q.accepted_answer_id = a.id
                """, window);
        long unresolved = count("""
                SELECT COUNT(*) FROM qa_question q
                WHERE q.course_id = :courseId AND q.deleted_at IS NULL AND q.moderation_hidden = 0
                  AND q.accepted_answer_id IS NULL
                """, window);
        return new CourseActivity(newQuestions, newAnswers, acceptedAnswers, unresolved,
                topTags(window));
    }

    private long count(String sql, MapSqlParameterSource params) {
        Long value = jdbc.queryForObject(sql, params, Long.class);
        return value == null ? 0L : value;
    }

    private List<TagCount> topTags(MapSqlParameterSource window) {
        return jdbc.query("""
                        SELECT t.tag, COUNT(*) AS question_count
                        FROM qa_question q JOIN qa_question_tag t ON t.question_id = q.id
                        WHERE q.course_id = :courseId AND q.deleted_at IS NULL AND q.moderation_hidden = 0
                          AND q.created_at >= :from AND q.created_at < :to
                        GROUP BY t.tag
                        ORDER BY question_count DESC, t.tag ASC
                        LIMIT :limit
                        """, window.addValue("limit", TOP_TAG_LIMIT),
                (rs, i) -> new TagCount(rs.getString("tag"), rs.getLong("question_count")));
    }
}
