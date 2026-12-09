package com.campusoverflow.bootstrap.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.identity.application.audit.AuditLogEntry;
import com.campusoverflow.identity.application.audit.AuditLogFilter;
import com.campusoverflow.identity.application.audit.AuditLogQueryService;
import com.campusoverflow.shared.audit.AuditTrail;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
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
 * B12-1 审计查询集成测试（真实 MySQL + Flyway）：
 * 验证写入端 AuditTrail 与读端查询的闭环、各维度过滤、分页与排序，以及迁移补上的检索索引确实存在。
 */
@SpringBootTest
@Testcontainers
@TestPropertySource(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.session.SessionAutoConfiguration",
        "co.task.poll-interval-ms=60000"
})
class AuditLogQueryIT {

    @Container
    @ServiceConnection
    static MySQLContainer<?> mysql = new MySQLContainer<>(DockerImageName.parse("mysql:8.0.39"))
            .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci");

    private static final Actor ADMIN = new Actor(1L, "管理员", Role.ADMIN);
    private static final Actor TEACHER = new Actor(2L, "教师", Role.TEACHER);
    private static final Instant FROM = Instant.now().minus(Duration.ofHours(1));

    @Autowired
    AuditTrail audit;

    @Autowired
    AuditLogQueryService audits;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void writeAuditRows() {
        jdbc.update("DELETE FROM audit_log"); // 专用容器，清成确定的 3 行，避免用例间互相干扰
        audit.record("USER_VERIFIED", 1L, "USER", "42", "认证通过");
        audit.record("COURSE_BUDGET_ADJUSTED", 2L, "COURSE", "7", "追加 50 点");
        audit.record("USER_VERIFIED", 2L, "USER", "43", null);
    }

    @Test
    void 无过滤时按新到旧返回全部记录() {
        PageResult<AuditLogEntry> page = audits.search(ADMIN, AuditLogFilter.empty(), new PageRequest(1, 20));

        assertThat(page.total()).isEqualTo(countAll());
        assertThat(page.items()).isNotEmpty();
        assertThat(page.items()).extracting(AuditLogEntry::id).isSortedAccordingTo((a, b) -> Long.compare(b, a));
        assertThat(page.items()).extracting(AuditLogEntry::createdAt).doesNotContainNull();
    }

    @Test
    void 按动作与目标过滤只返回匹配记录() {
        PageResult<AuditLogEntry> page = audits.search(ADMIN,
                new AuditLogFilter("USER_VERIFIED", 2L, "USER", "43", null, null), new PageRequest(1, 20));

        assertThat(page.total()).isEqualTo(1);
        AuditLogEntry entry = page.items().get(0);
        assertThat(entry.action()).isEqualTo("USER_VERIFIED");
        assertThat(entry.actorId()).isEqualTo(2L);
        assertThat(entry.targetType()).isEqualTo("USER");
        assertThat(entry.targetId()).isEqualTo("43");
    }

    @Test
    void 时间范围过滤覆盖与不覆盖两种情况() {
        long recent = audits.search(ADMIN, new AuditLogFilter(null, null, null, null, FROM, null),
                new PageRequest(1, 20)).total();
        long past = audits.search(ADMIN, new AuditLogFilter(null, null, null, null,
                FROM.minus(Duration.ofDays(3)), FROM.minus(Duration.ofDays(2))), new PageRequest(1, 20)).total();

        assertThat(recent).isEqualTo(countAll());
        assertThat(past).isZero();
    }

    @Test
    void 分页返回单页且总数不受分页影响() {
        PageResult<AuditLogEntry> page = audits.search(ADMIN, AuditLogFilter.empty(), new PageRequest(1, 1));

        assertThat(page.items()).hasSize(1);
        assertThat(page.total()).isEqualTo(countAll());
        assertThat(page.totalPages()).isEqualTo(countAll());
    }

    @Test
    void 动作类型下拉包含写入过的动作且有序() {
        List<String> actions = audits.actions(ADMIN);

        assertThat(actions).contains("USER_VERIFIED", "COURSE_BUDGET_ADJUSTED").isSorted();
    }

    @Test
    void 非管理员不能读取审计日志() {
        assertThatThrownBy(() -> audits.search(TEACHER, AuditLogFilter.empty(), new PageRequest(1, 20)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void 迁移已为审计查询补上检索索引() {
        List<String> indexes = jdbc.queryForList("""
                SELECT DISTINCT index_name FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'audit_log'
                  AND index_name IN ('idx_audit_created', 'idx_audit_target')
                """, String.class);

        assertThat(indexes).containsExactlyInAnyOrder("idx_audit_created", "idx_audit_target");
    }

    private long countAll() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM audit_log", Long.class);
        return count == null ? 0 : count;
    }
}
