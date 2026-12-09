package com.campusoverflow.identity.infrastructure.audit;

import com.campusoverflow.identity.application.audit.AuditLogEntry;
import com.campusoverflow.identity.application.audit.AuditLogFilter;
import com.campusoverflow.identity.application.port.AuditLogQueryPort;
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
 * 审计日志读端：audit_log 是平台表，不属于任何限界上下文，这里只读不写。
 *
 * <p>条件只用「固定列名 + 命名参数」拼装：列名来自代码常量而非请求，值一律走参数绑定，
 * 因此不存在 SQL 注入面；无条件的维度直接不进 WHERE，保证能命中 idx_audit_* 索引。
 */
@Repository
public class JdbcAuditLogQuery implements AuditLogQueryPort {

    private static final String COLUMNS =
            "id, action, actor_id, target_type, target_id, detail, created_at";

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcAuditLogQuery(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public PageResult<AuditLogEntry> search(AuditLogFilter filter, PageRequest page) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = where(filter, params);

        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM audit_log" + where, params, Long.class);

        params.addValue("limit", page.size()).addValue("offset", page.offset());
        List<AuditLogEntry> items = jdbc.query(
                "SELECT " + COLUMNS + " FROM audit_log" + where + " ORDER BY id DESC LIMIT :limit OFFSET :offset",
                params, mapper());
        return new PageResult<>(items, total == null ? 0 : total, page.page(), page.size());
    }

    @Override
    public List<String> distinctActions() {
        return jdbc.queryForList("SELECT DISTINCT action FROM audit_log ORDER BY action",
                new MapSqlParameterSource(), String.class);
    }

    private static String where(AuditLogFilter filter, MapSqlParameterSource params) {
        List<String> conditions = new ArrayList<>();
        if (filter.action() != null) {
            conditions.add("action = :action");
            params.addValue("action", filter.action());
        }
        if (filter.actorId() != null) {
            conditions.add("actor_id = :actorId");
            params.addValue("actorId", filter.actorId());
        }
        if (filter.targetType() != null) {
            conditions.add("target_type = :targetType");
            params.addValue("targetType", filter.targetType());
        }
        if (filter.targetId() != null) {
            conditions.add("target_id = :targetId");
            params.addValue("targetId", filter.targetId());
        }
        if (filter.from() != null) {
            conditions.add("created_at >= :from");
            params.addValue("from", UtcTime.toDb(filter.from()));
        }
        if (filter.to() != null) {
            conditions.add("created_at <= :to");
            params.addValue("to", UtcTime.toDb(filter.to()));
        }
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }

    private static RowMapper<AuditLogEntry> mapper() {
        return (rs, rowNum) -> new AuditLogEntry(rs.getLong("id"), rs.getString("action"),
                rs.getObject("actor_id", Long.class), rs.getString("target_type"), rs.getString("target_id"),
                rs.getString("detail"), toInstant(rs.getObject("created_at", LocalDateTime.class)));
    }

    private static Instant toInstant(LocalDateTime value) {
        return value == null ? null : UtcTime.fromDb(value);
    }
}
