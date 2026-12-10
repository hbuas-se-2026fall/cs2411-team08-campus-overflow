package com.campusoverflow.discovery.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.discovery.application.fake.B11Fixtures;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.StubIdentity;
import com.campusoverflow.discovery.application.fake.GapFixtures.ManagingIdentity;
import com.campusoverflow.discovery.domain.duplicate.DuplicateStatus;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DuplicateCandidateServiceTest {

    private static final long COURSE = 1L;
    private static final Instant NOW = B11Fixtures.NOW;
    private static final Actor TEACHER = new Actor(7, "张老师", Role.TEACHER);
    private static final Actor OTHER_TEACHER = new Actor(9, "李老师", Role.TEACHER);

    private final B11Fixtures.InMemoryDuplicates candidates = new B11Fixtures.InMemoryDuplicates();
    private final B11Fixtures.StubDuplicateQuery queries = new B11Fixtures.StubDuplicateQuery();
    private final B11Fixtures.StubMergeApi merges = new B11Fixtures.StubMergeApi();
    private final ManagingIdentity identity = new ManagingIdentity().manager(TEACHER.userId())
            .manager(OTHER_TEACHER.userId());
    private final DuplicateCandidateService service = new DuplicateCandidateService(candidates, queries, merges,
            new TeachingAccessGuard(identity), Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void seedProfiles() {
        queries.profile(1, "红黑树的删除操作", "算法")
                .profile(2, "红黑树删除操作", "算法")
                .profile(4, "红黑树删除", "红黑树")
                .profile(3, "数据结构线性表", "数据结构");
    }

    @Test
    void scanPersistsRankedPairsWithinWindow() {
        DuplicateScanView result = service.scan(COURSE, null, null, TEACHER);

        assertThat(result.detected()).isEqualTo(2);
        assertThat(result.created()).isEqualTo(2);
        assertThat(result.updated()).isZero();
        assertThat(result.items()).extracting(DuplicateCandidateView::sourceQuestionId).containsExactly(2L, 1L);
        assertThat(result.items()).extracting(DuplicateCandidateView::targetQuestionId).containsExactly(4L, 2L);
        assertThat(result.items().get(0).similarity()).isEqualTo(0.6667);
        assertThat(result.items().get(0).sourceTitle()).isEqualTo("红黑树删除操作");
        assertThat(result.items().get(0).status()).isEqualTo("PENDING");
        assertThat(candidates.store).hasSize(2);
        assertThat(queries.queriedSince).isEqualTo(NOW.minus(180, ChronoUnit.DAYS));
    }

    @Test
    void rescanRefreshesExistingPairsWithoutDuplicating() {
        service.scan(COURSE, null, null, TEACHER);
        DuplicateScanView second = service.scan(COURSE, 90, 10, TEACHER);

        assertThat(second.detected()).isEqualTo(2);
        assertThat(second.created()).isZero();
        assertThat(second.updated()).isEqualTo(2);
        assertThat(candidates.store).hasSize(2);
        assertThat(queries.queriedSince).isEqualTo(NOW.minus(90, ChronoUnit.DAYS));
    }

    @Test
    void dismissedPairStaysDismissedAfterRescan() {
        service.scan(COURSE, null, null, TEACHER);
        long pairId = candidates.store.values().stream()
                .filter(item -> item.sourceQuestionId() == 1L)
                .findFirst().orElseThrow().id();

        service.dismiss(COURSE, pairId, TEACHER);
        service.scan(COURSE, null, null, TEACHER);

        assertThat(candidates.statusOf(pairId)).isEqualTo(DuplicateStatus.DISMISSED);
    }

    @Test
    void dismissIsIdempotentAndKeepsFirstHandler() {
        service.scan(COURSE, null, null, TEACHER);
        long pairId = candidates.store.keySet().iterator().next();

        service.dismiss(COURSE, pairId, TEACHER);
        service.dismiss(COURSE, pairId, OTHER_TEACHER);

        assertThat(candidates.store.get(pairId).handledBy()).isEqualTo(TEACHER.userId());
        assertThat(candidates.store.get(pairId).handledAt()).isEqualTo(NOW);
    }

    @Test
    void dismissingUnknownCandidateIsNotFound() {
        assertThatThrownBy(() -> service.dismiss(COURSE, 99, TEACHER))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("重复候选不存在");
    }

    @Test
    void candidateOfAnotherCourseCannotBeDismissed() {
        service.scan(COURSE, null, null, TEACHER);
        long pairId = candidates.store.keySet().iterator().next();

        assertThatThrownBy(() -> service.dismiss(2L, pairId, TEACHER))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("重复候选不存在");
    }

    @Test
    void listDefaultsToPendingAndAcceptsStatusFilter() {
        queries.view(view(1, "PENDING")).view(view(2, "DISMISSED"));

        assertThat(service.list(COURSE, null, null, TEACHER)).hasSize(1);
        assertThat(queries.lastStatus).isEqualTo(DuplicateStatus.PENDING);
        assertThat(service.list(COURSE, "dismissed", 10, TEACHER)).hasSize(1);
        assertThat(queries.lastStatus).isEqualTo(DuplicateStatus.DISMISSED);
        assertThat(queries.lastLimit).isEqualTo(10);
    }

    @Test
    void invalidParametersAreRejected() {
        assertThatThrownBy(() -> service.scan(COURSE, 0, null, TEACHER))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("1–720");
        assertThatThrownBy(() -> service.scan(COURSE, null, 500, TEACHER))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("1–200");
        assertThatThrownBy(() -> service.list(COURSE, "FOO", null, TEACHER))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("PENDING、DISMISSED 或 MERGED");
    }

    @Test
    void anonymousAndNonManagerAreRejected() {
        StubIdentity plain = new StubIdentity();
        DuplicateCandidateService unmanaged = new DuplicateCandidateService(candidates, queries, merges,
                new TeachingAccessGuard(plain), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThatThrownBy(() -> service.scan(COURSE, null, null, null))
                .isInstanceOf(ForbiddenException.class).hasMessageContaining("需要登录");
        assertThatThrownBy(() -> unmanaged.scan(COURSE, null, null, new Actor(8, "学生", Role.STUDENT)))
                .isInstanceOf(ForbiddenException.class).hasMessageContaining("无权");
        assertThat(candidates.store).isEmpty();
    }

    private static DuplicateCandidateView view(long id, String status) {
        return new DuplicateCandidateView(id, COURSE, id, "问题 " + id, id + 100, "问题 " + (id + 100),
                0.8, List.of("算法"), status, NOW, null);
    }
}
