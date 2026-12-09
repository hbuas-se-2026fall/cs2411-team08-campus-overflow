package com.campusoverflow.bootstrap.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.identity.application.governance.GovernanceRuleService;
import com.campusoverflow.identity.application.governance.RuleVersionGroup;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * B12-2 治理规则版本集成测试（真实 MySQL + Flyway）：
 * 迁移种子的 4 条基线规则是否落库、分组与「当前生效」判定、未来版本不影响当前、权限。
 */
@SpringBootTest
@Testcontainers
@TestPropertySource(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.session.SessionAutoConfiguration",
        "co.task.poll-interval-ms=60000"
})
class GovernanceRuleIT {

    @Container
    @ServiceConnection
    static MySQLContainer<?> mysql = new MySQLContainer<>(DockerImageName.parse("mysql:8.0.39"))
            .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci");

    private static final Actor ADMIN = new Actor(1L, "管理员", Role.ADMIN);
    private static final Actor STUDENT = new Actor(2L, "学生", Role.STUDENT);

    @Autowired
    GovernanceRuleService rules;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM governance_rule_version WHERE version = '9.9.9'");
    }

    @Test
    void 迁移种子落库且每条规则都有当前生效版本() {
        Integer seeded = jdbc.queryForObject("SELECT COUNT(*) FROM governance_rule_version", Integer.class);
        assertThat(seeded).isEqualTo(4);

        List<RuleVersionGroup> groups = rules.rules(ADMIN);

        assertThat(groups).extracting(RuleVersionGroup::ruleKey).containsExactly(
                "duplicate_candidate", "knowledge_gap", "report_dedup", "review_reminder");
        assertThat(groups).allSatisfy(group -> {
            assertThat(group.ruleName()).isNotBlank();
            assertThat(group.history()).isNotEmpty();
            assertThat(group.current()).isNotNull();
        });
        RuleVersionGroup dedup = groups.get(2);
        assertThat(dedup.current().version()).isEqualTo("1.0.0");
        assertThat(dedup.current().parameters()).contains("mergeWindowHours");
    }

    @Test
    void 未来生效的版本不改变当前版本() {
        jdbc.update("""
                INSERT INTO governance_rule_version
                    (rule_key, rule_name, version, summary, parameters, effective_from, created_at, created_by)
                VALUES ('report_dedup', '举报去重合并', '9.9.9', '尚未生效的下一版', '{"mergeWindowHours":12}',
                        ?, ?, NULL)
                """, Timestamp.from(Instant.parse("2099-01-01T00:00:00Z")), Timestamp.from(Instant.now()));

        RuleVersionGroup dedup = rules.rules(ADMIN).get(2);

        assertThat(dedup.current().version()).isEqualTo("1.0.0");
        assertThat(dedup.history()).extracting(view -> view.version()).containsExactly("9.9.9", "1.0.0");
    }

    @Test
    void 非管理员不能查看规则版本() {
        assertThatThrownBy(() -> rules.rules(STUDENT)).isInstanceOf(ForbiddenException.class);
    }
}
