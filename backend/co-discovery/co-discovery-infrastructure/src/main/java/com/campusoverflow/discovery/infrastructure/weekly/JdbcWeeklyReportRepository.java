package com.campusoverflow.discovery.infrastructure.weekly;

import com.campusoverflow.discovery.domain.weekly.TagCount;
import com.campusoverflow.discovery.domain.weekly.WeekWindow;
import com.campusoverflow.discovery.domain.weekly.WeeklyReport;
import com.campusoverflow.discovery.domain.weekly.WeeklyReportRepository;
import com.campusoverflow.shared.util.UtcTime;
import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * 周报快照持久化，刻意用 JDBC 而不是 JPA：
 * 写入是「幂等插入」——并发首次生成靠唯一键原子裁决，用 {@code ON DUPLICATE KEY} 一条语句解决，
 * 不会像 JPA save 那样抛冲突异常并污染外层事务（教学周报是只增不改的快照，不需要脏检查）。
 */
@Repository
public class JdbcWeeklyReportRepository implements WeeklyReportRepository {

    private static final String INSERT_REPORT = """
            INSERT INTO dis_weekly_report
                (course_id, week_start, new_questions, new_answers, accepted_answers,
                 unresolved_questions, high_gap_count, generated_at)
            VALUES (:courseId, :weekStart, :newQuestions, :newAnswers, :acceptedAnswers,
                    :unresolvedQuestions, :highGapCount, :generatedAt)
            ON DUPLICATE KEY UPDATE id = id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcWeeklyReportRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<WeeklyReport> find(long courseId, LocalDate weekStart) {
        ReportRow row = DataAccessUtils.singleResult(jdbc.query("""
                        SELECT id, course_id, week_start, new_questions, new_answers, accepted_answers,
                               unresolved_questions, high_gap_count, generated_at
                        FROM dis_weekly_report
                        WHERE course_id = :courseId AND week_start = :weekStart
                        """, new MapSqlParameterSource().addValue("courseId", courseId)
                        .addValue("weekStart", Date.valueOf(weekStart)),
                (rs, i) -> new ReportRow(rs.getLong("id"), rs.getLong("course_id"),
                        rs.getDate("week_start").toLocalDate(), rs.getLong("new_questions"),
                        rs.getLong("new_answers"), rs.getLong("accepted_answers"),
                        rs.getLong("unresolved_questions"), rs.getLong("high_gap_count"),
                        UtcTime.fromDb(rs.getObject("generated_at", LocalDateTime.class)))));
        return Optional.ofNullable(row).map(this::withTags);
    }

    @Override
    public WeeklyReport saveIfAbsent(WeeklyReport report) {
        LocalDate weekStart = report.window().start();
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(INSERT_REPORT, new MapSqlParameterSource()
                .addValue("courseId", report.courseId())
                .addValue("weekStart", Date.valueOf(weekStart))
                .addValue("newQuestions", report.newQuestions())
                .addValue("newAnswers", report.newAnswers())
                .addValue("acceptedAnswers", report.acceptedAnswers())
                .addValue("unresolvedQuestions", report.unresolvedQuestions())
                .addValue("highGapCount", report.highGapCount())
                .addValue("generatedAt", UtcTime.toDb(report.generatedAt())), keys, new String[] {"id"});
        if (keys.getKey() != null) {
            insertTags(keys.getKey().longValue(), report.topTags());
        }
        // 冲突时上面的 INSERT 未产生新行，读回先落库的快照，保证并发下两边看到同一份数据
        return find(report.courseId(), weekStart).orElseThrow();
    }

    private void insertTags(long reportId, List<TagCount> tags) {
        if (tags.isEmpty()) {
            return;
        }
        jdbc.batchUpdate("INSERT INTO dis_weekly_report_tag (report_id, tag, question_count) "
                        + "VALUES (:reportId, :tag, :questionCount)",
                tags.stream().map(tag -> new MapSqlParameterSource()
                        .addValue("reportId", reportId)
                        .addValue("tag", tag.tag())
                        .addValue("questionCount", tag.questionCount()))
                        .toArray(MapSqlParameterSource[]::new));
    }

    private WeeklyReport withTags(ReportRow row) {
        List<TagCount> tags = new ArrayList<>(jdbc.query("""
                        SELECT tag, question_count FROM dis_weekly_report_tag
                        WHERE report_id = :reportId
                        ORDER BY question_count DESC, tag ASC
                        """, new MapSqlParameterSource("reportId", row.id()),
                (rs, i) -> new TagCount(rs.getString("tag"), rs.getLong("question_count"))));
        return WeeklyReport.reconstitute(row.id(), row.courseId(), WeekWindow.ofStart(row.weekStart()),
                row.newQuestions(), row.newAnswers(), row.acceptedAnswers(), row.unresolvedQuestions(),
                row.highGapCount(), tags, row.generatedAt());
    }

    private record ReportRow(long id, long courseId, LocalDate weekStart, long newQuestions, long newAnswers,
                             long acceptedAnswers, long unresolvedQuestions, long highGapCount,
                             Instant generatedAt) {
    }
}
