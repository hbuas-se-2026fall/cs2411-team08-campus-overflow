package com.campusoverflow.discovery.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.discovery.application.fake.B11Fixtures;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.StubIdentity;
import com.campusoverflow.discovery.application.fake.GapFixtures.ManagingIdentity;
import com.campusoverflow.discovery.domain.duplicate.DuplicateCandidate;
import com.campusoverflow.discovery.domain.duplicate.DuplicateStatus;
import com.campusoverflow.qa.api.MergeQuestionsApi.MergeQuestionsCommand;
import com.campusoverflow.qa.api.MergeQuestionsApi.MergeResult;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ConflictException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** B13-2：候选确认合并的编排（权限、候选状态、悬赏投影、幂等）。 */
class DuplicateCandidateMergeTest {

    private static final long COURSE = 1L;
    private static final long SOURCE = 12L;
    private static final long TARGET = 18L;
    private static final Instant NOW = B11Fixtures.NOW;
    private static final Actor TEACHER = new Actor(7, "张老师", Role.TEACHER);
    private static final String REASON = "与 #18 重复，回答更完整";

    private final B11Fixtures.InMemoryDuplicates candidates = new B11Fixtures.InMemoryDuplicates();
    private final B11Fixtures.StubDuplicateQuery queries = new B11Fixtures.StubDuplicateQuery();
    private final B11Fixtures.StubMergeApi merges = new B11Fixtures.StubMergeApi();
    private final ManagingIdentity identity = new ManagingIdentity().manager(TEACHER.userId());
    private final DuplicateCandidateService service = new DuplicateCandidateService(candidates, queries, merges,
            new TeachingAccessGuard(identity), Clock.fixed(NOW, ZoneOffset.UTC));

    private long candidateId;

    @BeforeEach
    void seed() {
        queries.projected(SOURCE, COURSE, false);
        candidateId = candidates
                .save(DuplicateCandidate.detect(COURSE, SOURCE, TARGET, 0.82, List.of("算法"), NOW)).id();
    }

    @Test
    @DisplayName("正常合并：调用 qa 一次、候选置 MERGED、返回迁移统计")
    void mergeCallsQaOnceAndMarksCandidate() {
        DuplicateMergeView view = service.merge(TARGET, SOURCE, REASON, TEACHER);

        assertThat(view.candidateId()).isEqualTo(candidateId);
        assertThat(view.sourceQuestionId()).isEqualTo(SOURCE);
        assertThat(view.targetQuestionId()).isEqualTo(TARGET);
        assertThat(view.movedAnswers()).isEqualTo(2);
        assertThat(view.movedComments()).isEqualTo(3);
        assertThat(view.movedVotes()).isEqualTo(1);
        assertThat(view.droppedVotes()).isEqualTo(1);
        assertThat(view.alreadyMerged()).isFalse();

        assertThat(merges.calls).hasSize(1);
        MergeQuestionsCommand command = merges.calls.get(0);
        assertThat(command.sourceQuestionId()).isEqualTo(SOURCE);
        assertThat(command.targetQuestionId()).isEqualTo(TARGET);
        assertThat(command.actorId()).isEqualTo(TEACHER.userId());
        assertThat(command.reason()).isEqualTo(REASON);
        assertThat(command.sourceHasOpenBounty()).isFalse();
        assertThat(command.candidateId()).isEqualTo(candidateId);

        assertThat(candidates.statusOf(candidateId)).isEqualTo(DuplicateStatus.MERGED);
        assertThat(candidates.store.get(candidateId).handledBy()).isEqualTo(TEACHER.userId());
        assertThat(candidates.store.get(candidateId).handledAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("重复确认幂等：qa 返回已合并，候选保持首次处置人")
    void repeatedMergeIsIdempotent() {
        service.merge(TARGET, SOURCE, REASON, TEACHER);
        merges.returning(new MergeResult(SOURCE, TARGET, 2, 3, 1, 1, true));

        DuplicateMergeView again = service.merge(TARGET, SOURCE, REASON, TEACHER);

        assertThat(again.alreadyMerged()).isTrue();
        assertThat(again.movedAnswers()).isEqualTo(2);
        assertThat(candidates.statusOf(candidateId)).isEqualTo(DuplicateStatus.MERGED);
        assertThat(candidates.store.get(candidateId).handledBy()).isEqualTo(TEACHER.userId());
    }

    @Test
    @DisplayName("候选已被忽略：409，且不调用 qa")
    void dismissedCandidateCannotBeMerged() {
        candidates.save(candidates.store.get(candidateId).dismiss(TEACHER.userId(), NOW));

        assertThatThrownBy(() -> service.merge(TARGET, SOURCE, REASON, TEACHER))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("已被忽略");
        assertThat(merges.calls).isEmpty();
    }

    @Test
    @DisplayName("源题有进行中的悬赏：422，且不调用 qa")
    void openBountyBlocksMerge() {
        queries.projected(SOURCE, COURSE, true);

        assertThatThrownBy(() -> service.merge(TARGET, SOURCE, REASON, TEACHER))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("悬赏");
        assertThat(merges.calls).isEmpty();
        assertThat(candidates.statusOf(candidateId)).isEqualTo(DuplicateStatus.PENDING);
    }

    @Test
    @DisplayName("源题不在投影里：404，不泄露候选信息")
    void unknownSourceQuestionIsNotFound() {
        assertThatThrownBy(() -> service.merge(TARGET, 999L, REASON, TEACHER))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("不存在或不可见");
    }

    @Test
    @DisplayName("该问题对没有候选：404（合并必须先有候选，不能绕过扫描直接合）")
    void missingCandidateIsNotFound() {
        queries.projected(30L, COURSE, false);

        assertThatThrownBy(() -> service.merge(TARGET, 30L, REASON, TEACHER))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("重复候选");
        assertThat(merges.calls).isEmpty();
    }

    @Test
    @DisplayName("合并到自身：422 QA-1033（与 qa 同一错误码）")
    void selfMergeIsRejected() {
        assertThatThrownBy(() -> service.merge(SOURCE, SOURCE, REASON, TEACHER))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("自身");
        assertThat(merges.calls).isEmpty();
    }

    @Test
    @DisplayName("全局问题（无课程）：422 QA-1034")
    void globalQuestionCannotBeMerged() {
        queries.projected(SOURCE, null, false);

        assertThatThrownBy(() -> service.merge(TARGET, SOURCE, REASON, TEACHER))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("同一课程");
    }

    @Test
    @DisplayName("合并原因缺失或过短：422 DIS-1015")
    void reasonIsRequired() {
        assertThatThrownBy(() -> service.merge(TARGET, SOURCE, " ", TEACHER))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("合并原因");
        assertThatThrownBy(() -> service.merge(TARGET, SOURCE, "重", TEACHER))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("2–200");
        assertThat(merges.calls).isEmpty();
    }

    @Test
    @DisplayName("非本课程教师与匿名访问：403")
    void nonManagerIsForbidden() {
        Actor stranger = new Actor(8, "外校老师", Role.TEACHER);

        assertThatThrownBy(() -> service.merge(TARGET, SOURCE, REASON, stranger))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("无权");
        assertThatThrownBy(() -> service.merge(TARGET, SOURCE, REASON, null))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("需要登录");
        assertThat(merges.calls).isEmpty();
    }

    @Test
    @DisplayName("qa 侧拒绝时事务回滚语义：候选仍是 PENDING，可重试")
    void qaRejectionLeavesCandidatePending() {
        merges.failing(new BusinessRuleException("QA-1036", "源问题已有采纳答案，请先取消采纳再合并"));

        assertThatThrownBy(() -> service.merge(TARGET, SOURCE, REASON, TEACHER))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("采纳");
        assertThat(candidates.statusOf(candidateId)).isEqualTo(DuplicateStatus.PENDING);
    }

    @Test
    @DisplayName("学生即使能访问课程也不能合并")
    void studentIsForbidden() {
        StubIdentity plain = new StubIdentity();
        DuplicateCandidateService unmanaged = new DuplicateCandidateService(candidates, queries, merges,
                new TeachingAccessGuard(plain), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThatThrownBy(() -> unmanaged.merge(TARGET, SOURCE, REASON, new Actor(9, "学生", Role.STUDENT)))
                .isInstanceOf(ForbiddenException.class);
    }
}
