package com.campusoverflow.ai.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.ai.domain.Report;
import com.campusoverflow.ai.domain.ReportReasonType;
import com.campusoverflow.ai.domain.ReportRepository;
import com.campusoverflow.ai.domain.ReportStatus;
import com.campusoverflow.ai.domain.ReportTargetType;
import com.campusoverflow.shared.audit.AuditTrail;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** B12-3 管理端举报用例：权限、时间区间、终态幂等与审计留痕。 */
class ReportAdminServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T08:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final Actor ADMIN = new Actor(1L, "管理员", Role.ADMIN);
    private static final Actor TEACHER = new Actor(9L, "老师", Role.TEACHER);

    @Test
    void 非管理员不能跨课程巡检举报() {
        Fixture f = new Fixture();

        assertThatThrownBy(() -> f.service.search(TEACHER, ReportAdminFilter.empty(), new PageRequest(1, 20)))
                .isInstanceOf(ForbiddenException.class)
                .extracting(e -> ((ForbiddenException) e).code())
                .isEqualTo("AI-4014");
    }

    @Test
    void 非管理员不能驳回举报() {
        Fixture f = new Fixture();
        f.repo.put(openReport(5L));

        assertThatThrownBy(() -> f.service.dismiss(TEACHER, 5L, "无权限"))
                .isInstanceOf(ForbiddenException.class);
        assertThat(f.repo.db.get(5L).status()).isEqualTo(ReportStatus.OPEN);
    }

    @Test
    void 起始时间晚于结束时间被拒绝() {
        Fixture f = new Fixture();
        ReportAdminFilter filter = new ReportAdminFilter(null, null, null, null,
                NOW, NOW.minus(Duration.ofHours(1)));

        assertThatThrownBy(() -> f.service.search(ADMIN, filter, new PageRequest(1, 20)))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).code())
                .isEqualTo("AI-4022");
    }

    @Test
    void 时间跨度超过一年被拒绝() {
        Fixture f = new Fixture();
        ReportAdminFilter filter = new ReportAdminFilter(null, null, null, null, NOW,
                NOW.plus(Duration.ofDays(400)));

        assertThatThrownBy(() -> f.service.search(ADMIN, filter, new PageRequest(1, 20)))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).code())
                .isEqualTo("AI-4023");
    }

    @Test
    void 筛选条件原样传到读端() {
        Fixture f = new Fixture();
        ReportAdminFilter filter = new ReportAdminFilter(ReportStatus.OPEN, ReportTargetType.ANSWER,
                ReportReasonType.SPAM, 7L, NOW.minus(Duration.ofDays(2)), NOW);

        f.service.search(ADMIN, filter, new PageRequest(2, 10));

        assertThat(f.queries.lastFilter).isEqualTo(filter);
        assertThat(f.queries.lastPage.page()).isEqualTo(2);
    }

    @Test
    void 驳回举报落终态并写审计() {
        Fixture f = new Fixture();
        f.repo.put(openReport(11L));

        AdminReportView view = f.service.dismiss(ADMIN, 11L, "  重复举报  ");

        assertThat(view.status()).isEqualTo("DISMISSED");
        assertThat(view.resolvedAt()).isEqualTo(NOW);
        assertThat(f.repo.db.get(11L).status()).isEqualTo(ReportStatus.DISMISSED);
        assertThat(f.audit.records).hasSize(1);
        AuditRecord record = f.audit.records.get(0);
        assertThat(record.action()).isEqualTo("REPORT_DISMISSED");
        assertThat(record.actorId()).isEqualTo(1L);
        assertThat(record.targetId()).isEqualTo("11");
        assertThat(record.detail()).isEqualTo("重复举报");
    }

    @Test
    void 受理举报落终态并写审计() {
        Fixture f = new Fixture();
        f.repo.put(openReport(12L));

        AdminReportView view = f.service.resolve(ADMIN, 12L, null);

        assertThat(view.status()).isEqualTo("RESOLVED");
        assertThat(f.audit.records.get(0).action()).isEqualTo("REPORT_RESOLVED");
        assertThat(f.audit.records.get(0).detail()).isNull();
    }

    @Test
    void 已处理的举报不能再次处置() {
        Fixture f = new Fixture();
        Report report = openReport(13L);
        report.dismiss(NOW);
        f.repo.put(report);

        assertThatThrownBy(() -> f.service.resolve(ADMIN, 13L, "再处理一次"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).code())
                .isEqualTo("AI-4015");
        assertThat(f.audit.records).isEmpty();
    }

    @Test
    void 举报不存在返回404() {
        Fixture f = new Fixture();

        assertThatThrownBy(() -> f.service.dismiss(ADMIN, 404L, null))
                .isInstanceOf(NotFoundException.class);
    }

    private static Report openReport(long id) {
        return Report.open(id, 1L, 10L, ReportTargetType.QUESTION, 10L, 100L,
                ReportReasonType.SPAM, "广告", NOW.minus(Duration.ofHours(3)));
    }

    private record AuditRecord(String action, Long actorId, String targetType, String targetId, String detail) {
    }

    private static final class Fixture {

        private final FakeReportRepository repo = new FakeReportRepository();
        private final FakeReportQuery queries = new FakeReportQuery();
        private final FakeAuditTrail audit = new FakeAuditTrail();
        private final ReportAdminService service = new ReportAdminService(repo, queries, audit, CLOCK);
    }

    private static final class FakeReportRepository implements ReportRepository {

        private final Map<Long, Report> db = new LinkedHashMap<>();

        void put(Report report) {
            db.put(report.id(), report);
        }

        @Override
        public Report save(Report report) {
            db.put(report.id(), report);
            return report;
        }

        @Override
        public Optional<Report> findById(long id) {
            return Optional.ofNullable(db.get(id));
        }

        @Override
        public PageResult<Report> findByCourse(long courseId, ReportStatus status, PageRequest page) {
            return PageResult.empty(page.page(), page.size());
        }

        @Override
        public Optional<Report> findMergeable(ReportTargetType targetType, long targetId,
                                              ReportReasonType reasonType, Instant since) {
            return Optional.empty();
        }

        @Override
        public Optional<Report> findByReviewTaskId(long reviewTaskId) {
            return Optional.empty();
        }
    }

    private static final class FakeReportQuery implements ReportQueryPort {

        private ReportAdminFilter lastFilter;
        private PageRequest lastPage;

        @Override
        public PageResult<AdminReportView> search(ReportAdminFilter filter, PageRequest page) {
            this.lastFilter = filter;
            this.lastPage = page;
            return PageResult.empty(page.page(), page.size());
        }
    }

    private static final class FakeAuditTrail implements AuditTrail {

        private final List<AuditRecord> records = new ArrayList<>();

        @Override
        public void record(String action, Long actorId, String targetType, String targetId, String detail) {
            records.add(new AuditRecord(action, actorId, targetType, targetId, detail));
        }
    }
}
