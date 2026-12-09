package com.campusoverflow.discovery.infrastructure.gap;

import com.campusoverflow.discovery.application.port.GapQueryPort;
import com.campusoverflow.discovery.domain.gap.GapCandidate;
import com.campusoverflow.shared.util.UtcTime;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 困惑点读端：只读搜索投影（dis_search_doc / dis_question_tag）。
 * 已删除与被治理隐藏的问题不参与统计，避免把不可见内容算作教学难点。
 */
@Repository
public class JdbcGapQuery implements GapQueryPort {

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcGapQuery(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<GapCandidate> loadCandidates(long courseId, Instant since) {
        List<GapCandidate> docs = jdbc.query("""
                        SELECT question_id, course_id, title, answer_count, score, accepted, last_activity_at
                        FROM dis_search_doc
                        WHERE course_id = :courseId AND deleted = FALSE AND moderation_hidden = FALSE
                          AND last_activity_at >= :since
                        """, new MapSqlParameterSource().addValue("courseId", courseId)
                        .addValue("since", UtcTime.toDb(since)),
                (rs, i) -> new GapCandidate(rs.getLong("question_id"), rs.getObject("course_id", Long.class),
                        rs.getString("title"), rs.getInt("answer_count"), rs.getInt("score"),
                        rs.getBoolean("accepted"), List.of(), toInstant(rs.getObject("last_activity_at",
                        LocalDateTime.class))));
        if (docs.isEmpty()) {
            return List.of();
        }
        Map<Long, List<String>> tags = loadTags(docs.stream().map(GapCandidate::questionId).toList());
        List<GapCandidate> result = new ArrayList<>(docs.size());
        for (GapCandidate doc : docs) {
            result.add(new GapCandidate(doc.questionId(), doc.courseId(), doc.title(), doc.answerCount(),
                    doc.score(), doc.accepted(), tags.getOrDefault(doc.questionId(), List.of()),
                    doc.lastActivityAt()));
        }
        return result;
    }

    @Override
    public boolean existsInCourse(long questionId, long courseId) {
        Integer count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM dis_search_doc
                        WHERE question_id = :questionId AND course_id = :courseId
                          AND deleted = FALSE AND moderation_hidden = FALSE
                        """, new MapSqlParameterSource().addValue("questionId", questionId)
                        .addValue("courseId", courseId), Integer.class);
        return count != null && count > 0;
    }

    private Map<Long, List<String>> loadTags(List<Long> questionIds) {
        Map<Long, List<String>> tags = new HashMap<>();
        jdbc.query("SELECT question_id, tag FROM dis_question_tag WHERE question_id IN (:ids)",
                new MapSqlParameterSource("ids", questionIds),
                rs -> {
                    tags.computeIfAbsent(rs.getLong("question_id"), k -> new ArrayList<>()).add(rs.getString("tag"));
                });
        return tags;
    }

    private static Instant toInstant(LocalDateTime value) {
        return value == null ? null : UtcTime.fromDb(value);
    }
}
