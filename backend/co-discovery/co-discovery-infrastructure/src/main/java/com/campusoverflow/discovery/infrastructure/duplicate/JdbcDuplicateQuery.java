package com.campusoverflow.discovery.infrastructure.duplicate;

import com.campusoverflow.discovery.application.DuplicateCandidateView;
import com.campusoverflow.discovery.application.port.DuplicateQueryPort;
import com.campusoverflow.discovery.application.port.DuplicateQueryPort.ProjectedQuestion;
import com.campusoverflow.discovery.application.port.GapQueryPort;
import com.campusoverflow.discovery.domain.duplicate.DuplicateStatus;
import com.campusoverflow.discovery.domain.duplicate.QuestionProfile;
import com.campusoverflow.shared.util.UtcTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 重复候选读端。
 *
 * <p>问题快照直接复用困惑点的读端口（同一份 dis_search_doc / dis_question_tag 投影），
 * 避免两条 SQL 各写一遍后可见性口径漂移；候选列表需要两侧标题，才单独写 JOIN 查询。
 */
@Repository
public class JdbcDuplicateQuery implements DuplicateQueryPort {

    private static final String MISSING_TITLE = "(问题已删除或不可见)";

    private final GapQueryPort gaps;
    private final NamedParameterJdbcTemplate jdbc;

    public JdbcDuplicateQuery(GapQueryPort gaps, NamedParameterJdbcTemplate jdbc) {
        this.gaps = gaps;
        this.jdbc = jdbc;
    }

    @Override
    public List<QuestionProfile> loadProfiles(long courseId, Instant since) {
        return gaps.loadCandidates(courseId, since).stream()
                .map(candidate -> new QuestionProfile(candidate.questionId(), candidate.title(), candidate.tags(),
                        candidate.answerCount(), candidate.accepted(), candidate.lastActivityAt()))
                .toList();
    }

    @Override
    public List<DuplicateCandidateView> loadCandidates(long courseId, DuplicateStatus status, int limit) {
        return jdbc.query("""
                        SELECT c.id, c.course_id, c.source_question_id, c.target_question_id, c.similarity,
                               c.shared_tags, c.status, c.detected_at, c.handled_at,
                               s.title AS source_title, t.title AS target_title
                        FROM dis_duplicate_candidate c
                        LEFT JOIN dis_search_doc s ON s.question_id = c.source_question_id
                        LEFT JOIN dis_search_doc t ON t.question_id = c.target_question_id
                        WHERE c.course_id = :courseId AND c.status = :status
                        ORDER BY c.similarity DESC, c.id ASC
                        LIMIT :limit
                        """, new MapSqlParameterSource()
                        .addValue("courseId", courseId)
                        .addValue("status", status.name())
                        .addValue("limit", limit),
                (rs, i) -> new DuplicateCandidateView(rs.getLong("id"), rs.getLong("course_id"),
                        rs.getLong("source_question_id"), title(rs.getString("source_title")),
                        rs.getLong("target_question_id"), title(rs.getString("target_title")),
                        rs.getDouble("similarity"), splitTags(rs.getString("shared_tags")),
                        rs.getString("status"), toInstant(rs.getObject("detected_at", LocalDateTime.class)),
                        toInstant(rs.getObject("handled_at", LocalDateTime.class))));
    }

    @Override
    public Optional<ProjectedQuestion> findProjected(long questionId) {
        List<ProjectedQuestion> rows = jdbc.query("""
                        SELECT course_id, bounty_open FROM dis_search_doc WHERE question_id = :id
                        """, new MapSqlParameterSource("id", questionId),
                (rs, i) -> new ProjectedQuestion(nullableLong(rs, "course_id"), rs.getBoolean("bounty_open")));
        return rows.stream().findFirst();
    }

    private static String title(String raw) {
        return raw == null ? MISSING_TITLE : raw;
    }

    private static List<String> splitTags(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(",")).map(String::trim).filter(tag -> !tag.isEmpty()).toList();
    }

    private static Instant toInstant(LocalDateTime value) {
        return value == null ? null : UtcTime.fromDb(value);
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }
}
