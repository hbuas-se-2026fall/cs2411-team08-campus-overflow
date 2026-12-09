package com.campusoverflow.bootstrap.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.ai.application.AdminReportView;
import com.campusoverflow.ai.application.ReportAdminFilter;
import com.campusoverflow.ai.application.ReportAdminService;
import com.campusoverflow.ai.domain.ReportReasonType;
import com.campusoverflow.ai.domain.ReportStatus;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.sql.Timestamp;
import java.time.Instant;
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
 * B12-3 管理端举报巡检集成测试（真实 MySQL + Flyway）：
 * 读端过滤与排序、终态处置后读端可见、管理员权限。
 */
@SpringBootTest
@Testcontainers
@TestPropertySource(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.session.SessionAutoConfiguration",
        "co.task.poll-interval-ms=60000"
})
class ReportAdminQueryIT {

    @Container
    @ServiceConnection
    static MySQLContainer<?> mysql = new MySQLContainer<>(DockerImageName.parse("mysql:8.0.39"))
            .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci");

    private static final Actor ADMIN = new Actor(1L, "管理员", Role.ADMIN);
    private static final Actor TEACHER = new Actor(2L, "老师", Role.TEACHER);
    private static final Instant RECENT = Instant.parse("2026-12-09T06:00:00Z");
    private static final Instant OLD = Instant.parse("2026-12-01T06:00:00Z");

    @Autowired
    ReportAdminService service;

    @Autowired
    JdbcTemplate jdbc;

    private long openQuestionId;
    private long openAnswerId;
    private long resolvedId;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM ai_report");
        openQuestionId = insert(10L, 10L, "QUESTION", 10L, "OPEN", "SPAM", RECENT);
        openAnswerId = insert(10L, 10L, "ANSWER", 33L, "OPEN", "WRONG", RECENT.minusSeconds(3600));
        resolvedId = insert(20L, 55L, "QUESTION", 55L, "RESOLVED", "INAPPROPRIATE", OLD);
    }

    @Test
    void 无过滤时返回全部举报且新到旧() {
        PageResult<AdminReportView> page = service.search(ADMIN, ReportAdminFilter.empty(), new PageRequest(1, 20));

        assertThat(page.total()).isEqualTo(3);
        assertThat(page.items()).extracting(AdminReportView::id)
                .containsExactly(resolvedId, openAnswerId, openQuestionId);
    }

    @Test
    void 按状态过滤只返回该状态() {
        ReportAdminFilter filter = new ReportAdminFilter(ReportStatus.OPEN, null, null, null, null, null);

        PageResult<AdminReportView> page = service.search(ADMIN, filter, new PageRequest(1, 20));

        assertThat(page.items()).hasSize(2);
        assertThat(page.items()).extracting(AdminReportView::status).containsOnly("OPEN");
    }

    @Test
    void 按课程过滤只返回该课程() {
        ReportAdminFilter filter = new ReportAdminFilter(null, null, null, 10L, null, null);

        PageResult<AdminReportView> page = service.search(ADMIN, filter, new PageRequest(1, 20));

        // total 必须与过滤后的明细同口径：统计 SQL 漏条件会让分页页数虚高、末页空白
        assertThat(page.total()).isEqualTo(2);
        assertThat(page.items()).hasSize(2);
        assertThat(page.items()).extracting(AdminReportView::courseId).containsOnly(10L);
    }

    @Test
    void 按时间过滤排除窗口外的举报() {
        ReportAdminFilter filter = new ReportAdminFilter(null, null, null, null, RECENT.minusSeconds(7200), null);

        PageResult<AdminReportView> page = service.search(ADMIN, filter, new PageRequest(1, 20));

        assertThat(page.items()).extracting(AdminReportView::id).containsExactly(openAnswerId, openQuestionId);
    }

    @Test
    void 驳回后读端可见终态与处理时间() {
        AdminReportView closed = service.dismiss(ADMIN, openQuestionId, "重复举报");

        assertThat(closed.status()).isEqualTo("DISMISSED");
        assertThat(closed.resolvedAt()).isNotNull();

        ReportAdminFilter filter = new ReportAdminFilter(null, null, ReportReasonType.SPAM, null, null, null);
        AdminReportView reloaded = service.search(ADMIN, filter, new PageRequest(1, 20)).items().get(0);
        assertThat(reloaded.id()).isEqualTo(openQuestionId);
        assertThat(reloaded.status()).isEqualTo("DISMISSED");
        assertThat(reloaded.resolvedAt()).isNotNull();
    }

    @Test
    void 非管理员不能巡检举报() {
        assertThatThrownBy(() -> service.search(TEACHER, ReportAdminFilter.empty(), new PageRequest(1, 20)))
                .isInstanceOf(ForbiddenException.class);
    }

    private long insert(long courseId, long questionId, String targetType, long targetId, String status,
                        String reasonType, Instant createdAt) {
        jdbc.update("""
                INSERT INTO ai_report (course_id, question_id, target_type, target_id, reporter_id,
                                       reason_type, detail, `status`, merged_count, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1, ?)
                """, courseId, questionId, targetType, targetId, 100L, reasonType, "冒烟举报", status,
                Timestamp.from(createdAt));
        Long id = jdbc.queryForObject("SELECT MAX(id) FROM ai_report", Long.class);
        return id == null ? 0 : id;
    }
}
