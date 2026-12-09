package com.campusoverflow.discovery.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.StubIdentity;
import com.campusoverflow.discovery.application.fake.GapFixtures;
import com.campusoverflow.discovery.application.fake.GapFixtures.InMemoryFollowups;
import com.campusoverflow.discovery.application.fake.GapFixtures.InMemoryGapQuery;
import com.campusoverflow.discovery.application.fake.GapFixtures.ManagingIdentity;
import com.campusoverflow.discovery.domain.gap.FollowupStatus;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;

class KnowledgeGapServiceTest {

    private static final long COURSE = 1L;
    private static final Instant NOW = GapFixtures.NOW;
    private static final Actor TEACHER = new Actor(7, "张老师", Role.TEACHER);

    private final InMemoryGapQuery gaps = new InMemoryGapQuery();
    private final InMemoryFollowups followups = new InMemoryFollowups();
    private final ManagingIdentity identity = new ManagingIdentity();
    private final KnowledgeGapService service = new KnowledgeGapService(gaps, followups, identity,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private void seedCourse() {
        gaps.add(GapFixtures.candidate(1, COURSE, 0, false, 0, NOW.minus(10, ChronoUnit.DAYS), "数据结构"))
                .add(GapFixtures.candidate(2, COURSE, 2, false, 0, NOW.minus(1, ChronoUnit.DAYS), "算法"))
                .add(GapFixtures.candidate(3, COURSE, 1, true, 5, NOW.minus(2, ChronoUnit.DAYS), "算法"))
                .add(GapFixtures.candidate(4, COURSE, 0, false, -3, NOW.minus(10, ChronoUnit.DAYS), "算法"))
                .add(GapFixtures.candidate(50, 2L, 0, false, 0, NOW.minus(10, ChronoUnit.DAYS), "数据结构"));
        identity.manager(TEACHER.userId());
    }

    @Test
    void teacherSeesGapsRankedByScoreWithReasons() {
        seedCourse();

        KnowledgeGapReport report = service.report(COURSE, null, null, null, TEACHER);

        assertThat(report.items()).extracting(KnowledgeGapView::questionId).containsExactly(4L, 1L, 2L);
        KnowledgeGapView top = report.items().get(0);
        assertThat(top.gapLevel()).isEqualTo("HIGH");
        assertThat(top.gapScore()).isEqualTo(61);
        assertThat(top.reasons()).containsExactly("NO_ANSWER", "NO_ANSWER_STALE", "NEGATIVE_SCORE");
        assertThat(report.windowDays()).isEqualTo(30);
        assertThat(report.generatedAt()).isEqualTo(NOW);
        assertThat(gaps.queriedSince).isEqualTo(NOW.minus(30, ChronoUnit.DAYS));
    }

    @Test
    void acceptedQuestionAndOtherCourseAreExcluded() {
        seedCourse();

        KnowledgeGapReport report = service.report(COURSE, null, null, null, TEACHER);

        assertThat(report.items()).extracting(KnowledgeGapView::questionId).doesNotContain(3L, 50L);
    }

    @Test
    void windowNarrowsCandidateSet() {
        seedCourse();
        gaps.add(GapFixtures.candidate(9, COURSE, 0, false, 0, NOW.minus(40, ChronoUnit.DAYS), "算法"));

        KnowledgeGapReport report = service.report(COURSE, 7, null, null, TEACHER);

        assertThat(gaps.queriedSince).isEqualTo(NOW.minus(7, ChronoUnit.DAYS));
        assertThat(report.items()).extracting(KnowledgeGapView::questionId).doesNotContain(9L);
    }

    @Test
    void levelFilterAndLimitAreApplied() {
        seedCourse();

        assertThat(service.report(COURSE, null, "HIGH", null, TEACHER).items())
                .extracting(KnowledgeGapView::questionId).containsExactly(4L);
        assertThat(service.report(COURSE, null, null, 1, TEACHER).items())
                .extracting(KnowledgeGapView::questionId).containsExactly(4L);
    }

    @Test
    void tagClustersListTopOpenTags() {
        for (int i = 0; i < 6; i++) {
            gaps.add(GapFixtures.candidate(100 + i, COURSE, 0, false, 0, NOW.minus(1, ChronoUnit.DAYS),
                    "标签" + i));
        }
        identity.manager(TEACHER.userId());

        KnowledgeGapReport report = service.report(COURSE, null, null, null, TEACHER);

        assertThat(report.tagClusters()).hasSize(5);
        assertThat(report.tagClusters()).extracting(GapTagClusterView::openCount).containsOnly(1);
    }

    @Test
    void followupIsUpsertAndVisibleInReport() {
        seedCourse();

        service.markFollowup(COURSE, 1, "HANDLED", "下节课统一讲", TEACHER);
        assertThat(service.report(COURSE, null, null, null, TEACHER).items())
                .filteredOn(item -> item.questionId() == 1L)
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.followupStatus()).isEqualTo("HANDLED");
                    assertThat(item.followupNote()).isEqualTo("下节课统一讲");
                });

        service.markFollowup(COURSE, 1, "IGNORED", null, TEACHER);

        assertThat(followups.store).hasSize(1);
        assertThat(followups.statusOf(1)).isEqualTo(FollowupStatus.IGNORED);
    }

    @Test
    void clearingFollowupRestoresUntrackedState() {
        seedCourse();
        service.markFollowup(COURSE, 1, "HANDLED", null, TEACHER);

        service.clearFollowup(COURSE, 1, TEACHER);
        service.clearFollowup(COURSE, 1, TEACHER);

        assertThat(followups.store).isEmpty();
    }

    @Test
    void markingQuestionOfAnotherCourseIsRejected() {
        seedCourse();

        assertThatThrownBy(() -> service.markFollowup(COURSE, 50, "HANDLED", null, TEACHER))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("不属于本课程");
    }

    @Test
    void anonymousAndNonManagerAreRejected() {
        seedCourse();
        StubIdentity plain = new StubIdentity();
        KnowledgeGapService unmanaged = new KnowledgeGapService(gaps, followups, plain,
                Clock.fixed(NOW, ZoneOffset.UTC));

        assertThatThrownBy(() -> service.report(COURSE, null, null, null, null))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("需要登录");
        assertThatThrownBy(() -> unmanaged.report(COURSE, null, null, null,
                new Actor(8, "学生", Role.STUDENT)))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("无权");
    }

    @Test
    void adminCanReadWithoutCourseManagement() {
        seedCourse();
        KnowledgeGapService unmanaged = new KnowledgeGapService(gaps, followups, new StubIdentity(),
                Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(unmanaged.report(COURSE, null, null, null, new Actor(99, "管理员", Role.ADMIN)).items())
                .isNotEmpty();
    }

    @Test
    void invalidParametersAreRejected() {
        seedCourse();

        assertThatThrownBy(() -> service.report(COURSE, 0, null, null, TEACHER))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("1–180");
        assertThatThrownBy(() -> service.report(COURSE, null, "URGENT", null, TEACHER))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("level");
        assertThatThrownBy(() -> service.report(COURSE, null, null, 100, TEACHER))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("1–50");
        assertThatThrownBy(() -> service.markFollowup(COURSE, 1, "MERGED", null, TEACHER))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("HANDLED 或 IGNORED");
    }
}
