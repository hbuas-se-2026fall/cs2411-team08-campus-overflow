package com.campusoverflow.identity.infrastructure.governance;

import com.campusoverflow.identity.application.governance.RuleVersionEntry;
import com.campusoverflow.identity.application.port.RuleVersionQueryPort;
import com.campusoverflow.shared.util.UtcTime;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 治理规则版本读端：单条 SQL 全量取回（规则的条数是「规则域 × 版本数」，量级极小）。 */
@Repository
public class JdbcRuleVersionQuery implements RuleVersionQueryPort {

    private static final String SQL = """
            SELECT id, rule_key, rule_name, version, summary, parameters, effective_from, created_at
            FROM governance_rule_version
            ORDER BY rule_key, effective_from DESC, id DESC
            """;

    private final JdbcTemplate jdbc;

    public JdbcRuleVersionQuery(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<RuleVersionEntry> findAllOrdered() {
        return jdbc.query(SQL, (rs, rowNum) -> new RuleVersionEntry(
                rs.getLong("id"),
                rs.getString("rule_key"),
                rs.getString("rule_name"),
                rs.getString("version"),
                rs.getString("summary"),
                rs.getString("parameters"),
                UtcTime.fromDb(rs.getObject("effective_from", LocalDateTime.class)),
                UtcTime.fromDb(rs.getObject("created_at", LocalDateTime.class))));
    }
}
