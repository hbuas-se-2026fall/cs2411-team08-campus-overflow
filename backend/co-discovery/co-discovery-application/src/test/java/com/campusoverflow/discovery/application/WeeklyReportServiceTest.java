package com.campusoverflow.discovery.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.discovery.application.fake.B11Fixtures;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.StubIdentity;
import com.campusoverflow.discovery.application.fake.GapFixtures;
import com.campusoverflow.discovery.application.fake.GapFixtures.InMemoryGapQuery;
import com.campusoverflow.discovery.application.fake.GapFixtures.ManagingIdentity;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class WeeklyReportServiceTest {

    private static final long COURSE = 1L;
    private static final Instant NOW = B11Fixtures.NOW;
    private static final Actor TEACHER = new Actor(7, "张老师", Role.TEACHER);

    private final B11Fixtures.InMemoryWeeklyReports reports = new B11Fixtures.InMemoryWeeklyReports();
    private final B11Fixtures.StubActivity activity = new B11Fixtures.StubActivity();
    private final InMemoryGapQuery gaps = new InMemoryGapQuery();
    private final ManagingIdentity identity = new ManagingIdentity().manager(TEACHER.userId());
    private final WeeklyReportService service = new WeeklyReportService(reports, activity, gaps,
            new TeachingAccessGuard(identity), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void latestWeekIsGeneratedFromQaActivityAndPersisted() {
        activity.returning(5, 8, 4, 2, B11Fixtures.tag("算法", 3), B11Fixtures.tag("数据结构", 2));

        WeeklyReportView view = service.latest(COURSE, TEACHER);

        assertThat(view.week()).isEqualTo("2026-W49");
        assertThat(view.weekStart()).isEqualTo("2026-11-30");
        assertThat(view.weekEnd()).isEqualTo("2026-12-06");
        assertThat(view.newQuestions()).isEqualTo(5);
        assertThat(view.newAnswers()).isEqualTo(8);
        assertThat(view.acceptedAnswers()).isEqualTo(4);
        assertThat(view.acceptanceRate()).isEqualTo(0.5);
        assertThat(view.unresolvedQuestions()).isEqualTo(2);
        assertThat(view.topTags()).extracting(WeeklyReportView.TagView::tag).containsExactly("算法", "数据结构");
        assertThat(view.generatedAt()).isEqualTo(NOW);
        assertThat(reports.store).hasSize(1);
        assertThat(activity.calls).containsExactly("1@2026-11-30T00:00:00Z..2026-12-07T00:00:00Z");
    }

    @Test
    void repeatedRequestReadsSnapshotInsteadOfRegenerating() {
        activity.returning(5, 8, 4, 2, B11Fixtures.tag("算法", 3));

        service.latest(COURSE, TEACHER);
        activity.returning(99, 99, 99, 99);
        WeeklyReportView second = service.latest(COURSE, TEACHER);

        assertThat(second.newQuestions()).isEqualTo(5);
        assertThat(second.newAnswers()).isEqualTo(8);
        assertThat(activity.calls).hasSize(1);
        assertThat(reports.writes).isEqualTo(1);
    }

    @Test
    void explicitWeekUsesIsoMondayToMondayWindow() {
        activity.returning(1, 1, 0, 0);

        WeeklyReportView view = service.byWeek(COURSE, "2026-W48", TEACHER);

        assertThat(view.week()).isEqualTo("2026-W48");
        assertThat(view.weekStart()).isEqualTo("2026-11-23");
        assertThat(activity.calls).containsExactly("1@2026-11-23T00:00:00Z..2026-11-30T00:00:00Z");
    }

    @Test
    void runningWeekCannotBeReported() {
        assertThatThrownBy(() -> service.byWeek(COURSE, "2026-W50", TEACHER))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("尚未结束");
        assertThat(reports.store).isEmpty();
    }

    @Test
    void malformedWeekIsRejected() {
        assertThatThrownBy(() -> service.byWeek(COURSE, "2026-49", TEACHER))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("格式");
    }

    @Test
    void acceptanceRateIsZeroWhenNoAnswers() {
        activity.returning(3, 0, 0, 1);

        assertThat(service.latest(COURSE, TEACHER).acceptanceRate()).isZero();
    }

    @Test
    void highGapCountOnlyCountsHighGapsActiveInsideTheWeek() {
        // 周末基准：2026-12-07；无回答 40 + 负分（-10 → 20）= 60 → HIGH
        gaps.add(GapFixtures.candidate(1, COURSE, 0, false, -10, Instant.parse("2026-12-02T00:00:00Z"), "算法"))
                // 无回答 40，5 天前还有动静 → MEDIUM
                .add(GapFixtures.candidate(2, COURSE, 0, false, 0, Instant.parse("2026-12-03T00:00:00Z"), "算法"))
                // 该周之前就没动静了，不参与本周统计
                .add(GapFixtures.candidate(3, COURSE, 0, false, -10, Instant.parse("2026-11-01T00:00:00Z"), "算法"));
        activity.returning(3, 0, 0, 3);

        assertThat(service.latest(COURSE, TEACHER).highGapCount()).isEqualTo(1);
        assertThat(gaps.queriedSince).isEqualTo(Instant.parse("2026-11-30T00:00:00Z"));
    }

    @Test
    void anonymousAndNonManagerAreRejected() {
        StubIdentity plain = new StubIdentity();
        WeeklyReportService unmanaged = new WeeklyReportService(reports, activity, gaps,
                new TeachingAccessGuard(plain), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThatThrownBy(() -> service.latest(COURSE, null))
                .isInstanceOf(ForbiddenException.class).hasMessageContaining("需要登录");
        assertThatThrownBy(() -> unmanaged.latest(COURSE, new Actor(8, "学生", Role.STUDENT)))
                .isInstanceOf(ForbiddenException.class).hasMessageContaining("无权");
        assertThat(reports.store).isEmpty();
    }

    @Test
    void adminCanReadWithoutCourseManagement() {
        StubIdentity plain = new StubIdentity();
        WeeklyReportService unmanaged = new WeeklyReportService(reports, activity, gaps,
                new TeachingAccessGuard(plain), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(unmanaged.latest(COURSE, new Actor(99, "管理员", Role.ADMIN)).week()).isEqualTo("2026-W49");
    }
}
