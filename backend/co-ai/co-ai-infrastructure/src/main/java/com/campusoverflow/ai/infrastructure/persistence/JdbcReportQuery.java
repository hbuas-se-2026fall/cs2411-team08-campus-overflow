package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.application.AdminReportView;
import com.campusoverflow.ai.application.ReportAdminFilter;
import com.campusoverflow.ai.application.ReportQueryPort;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.util.UtcTime;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 管理端举报读端（B12-3）：跨课程检索 ai_report。
 *
 * <p>条件只出现常量列名、值走命名参数；未给出的维度不进 WHERE，保证命中
 * idx_ai_report_course / idx_ai_report_status_created。
 */
@Repository
public class JdbcReportQuery implements ReportQueryPort {

    private static final String COLUMNS = "id, course_id, question_id, target_type, target_id, reporter_id, "
            + "reason_type, detail, `status`, merged_count, review_task_id, created_at, resolved_at";

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcReportQuery(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public PageResult<AdminReportView> search(ReportAdminFilter filter, PageRequest page) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        List<String> conditions = new ArrayList<>();
        if (filter.status() != null) {
            conditions.add("`status` = :status");
            params.addValue("status", filter.status().name());
        }
        if (filter.targetType() != null) {
            conditions.add("target_type = :targetType");
            params.addValue("targetType", filter.targetType().name());
        }
        if (filter.reasonType() != null) {
            conditions.add("reason_type = :reasonType");
            params.addValue("reasonType", filter.reasonType().name());
        }
        // 课程筛选：管理员常在单课程视角下巡检；必须与其它维度一起组装，
        // 否则统计 SQL 会漏掉该条件、列表 SQL 却带上，total 与 items 口径不一致。
        if (filter.courseId() != null) {
            conditions.add("course_id = :courseId");
            params.addValue("courseId", filter.courseId());
        }
        if (filter.from() != null) {
            conditions.add("created_at >= :from");
            params.addValue("from", UtcTime.toDb(filter.from()));
        }
        if (filter.to() != null) {
            conditions.add("created_at <= :to");
            params.addValue("to", UtcTime.toDb(filter.to()));
        }

        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM ai_report" + where(conditions), params, Long.class);

        params.addValue("limit", page.size()).addValue("offset", page.offset());
        // 排序键必须唯一：同事务写入的多条举报 created_at 完全相同，按非唯一键排序时
        // MySQL 不保证行顺序，翻页会重复或漏项，故按自增 id 倒序。
        List<AdminReportView> items = jdbc.query(
                "SELECT " + COLUMNS + " FROM ai_report" + where(conditions)
                        + " ORDER BY id DESC LIMIT :limit OFFSET :offset",
                params, mapper());
        return new PageResult<>(items, total == null ? 0 : total, page.page(), page.size());
    }

    private static String where(List<String> conditions) {
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }

    private static RowMapper<AdminReportView> mapper() {
        return (rs, rowNum) -> new AdminReportView(rs.getLong("id"), rs.getLong("course_id"),
                rs.getLong("question_id"), rs.getString("target_type"), rs.getLong("target_id"),
                rs.getLong("reporter_id"), rs.getString("reason_type"), rs.getString("detail"),
                rs.getString("status"), rs.getInt("merged_count"), rs.getObject("review_task_id", Long.class),
                toInstant(rs.getObject("created_at", LocalDateTime.class)),
                toInstant(rs.getObject("resolved_at", LocalDateTime.class)));
    }

    private static Instant toInstant(LocalDateTime value) {
        return value == null ? null : UtcTime.fromDb(value);
    }
}
