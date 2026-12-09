package com.campusoverflow.identity.application.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.identity.application.port.AuditLogQueryPort;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuditLogQueryServiceTest {

    private static final Actor ADMIN = new Actor(1L, "管理员", Role.ADMIN);
    private static final Actor TEACHER = new Actor(2L, "教师", Role.TEACHER);

    private final FakeAuditLogQuery logs = new FakeAuditLogQuery();
    private final AuditLogQueryService service = new AuditLogQueryService(logs);

    @Test
    void 非管理员查询审计被拒绝() {
        assertThatThrownBy(() -> service.search(TEACHER, AuditLogFilter.empty(), new PageRequest(1, 20)))
                .isInstanceOf(ForbiddenException.class)
                .extracting(e -> ((ForbiddenException) e).code())
                .isEqualTo("ID-3001");
    }

    @Test
    void 非管理员列动作类型也被拒绝() {
        assertThatThrownBy(() -> service.actions(TEACHER))
                .isInstanceOf(ForbiddenException.class)
                .extracting(e -> ((ForbiddenException) e).code())
                .isEqualTo("ID-3001");
    }

    @Test
    void 起始时间晚于结束时间被拒绝() {
        AuditLogFilter filter = new AuditLogFilter(null, null, null, null,
                Instant.parse("2026-12-09T00:00:00Z"), Instant.parse("2026-12-08T00:00:00Z"));

        assertThatThrownBy(() -> service.search(ADMIN, filter, new PageRequest(1, 20)))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).code())
                .isEqualTo("ID-1016");
    }

    @Test
    void 时间跨度超过一年被拒绝() {
        Instant from = Instant.parse("2025-01-01T00:00:00Z");
        AuditLogFilter filter = new AuditLogFilter(null, null, null, null, from, from.plus(Duration.ofDays(367)));

        assertThatThrownBy(() -> service.search(ADMIN, filter, new PageRequest(1, 20)))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).code())
                .isEqualTo("ID-1017");
    }

    @Test
    void 跨度恰好一年允许通过() {
        Instant from = Instant.parse("2025-01-01T00:00:00Z");
        AuditLogFilter filter = new AuditLogFilter(null, null, null, null, from, from.plus(Duration.ofDays(366)));

        service.search(ADMIN, filter, new PageRequest(1, 20));

        assertThat(logs.lastFilter.to()).isEqualTo(from.plus(Duration.ofDays(366)));
    }

    @Test
    void 空白条件按不限处理且两端去空白() {
        AuditLogFilter filter = new AuditLogFilter("  ", null, " USER ", "", null, null);

        service.search(ADMIN, filter, new PageRequest(1, 20));

        assertThat(logs.lastFilter.action()).isNull();
        assertThat(logs.lastFilter.targetType()).isEqualTo("USER");
        assertThat(logs.lastFilter.targetId()).isNull();
    }

    @Test
    void 分页参数在进入端口前已被裁剪到边界内() {
        service.search(ADMIN, AuditLogFilter.empty(), new PageRequest(0, 500));

        assertThat(logs.lastPage.page()).isEqualTo(1);
        assertThat(logs.lastPage.size()).isEqualTo(PageRequest.MAX_SIZE);
    }

    @Test
    void 查询结果原样返回() {
        AuditLogEntry entry = new AuditLogEntry(7L, "USER_VERIFIED", 1L, "USER", "42",
                null, Instant.parse("2026-12-09T08:00:00Z"));
        logs.result = new PageResult<>(List.of(entry), 1, 1, 20);

        PageResult<AuditLogEntry> page = service.search(ADMIN, AuditLogFilter.empty(), new PageRequest(1, 20));

        assertThat(page.items()).containsExactly(entry);
        assertThat(page.total()).isEqualTo(1);
    }

    @Test
    void 动作类型按端口返回顺序透传() {
        logs.actions = List.of("COURSE_BUDGET_ADJUSTED", "USER_VERIFIED");

        assertThat(service.actions(ADMIN)).containsExactly("COURSE_BUDGET_ADJUSTED", "USER_VERIFIED");
    }

    /** 假件：只记录收到的参数，不碰数据库。 */
    private static final class FakeAuditLogQuery implements AuditLogQueryPort {

        private AuditLogFilter lastFilter;
        private PageRequest lastPage;
        private PageResult<AuditLogEntry> result = PageResult.empty(1, 20);
        private List<String> actions = new ArrayList<>();

        @Override
        public PageResult<AuditLogEntry> search(AuditLogFilter filter, PageRequest page) {
            this.lastFilter = filter;
            this.lastPage = page;
            return result;
        }

        @Override
        public List<String> distinctActions() {
            return actions;
        }
    }
}
