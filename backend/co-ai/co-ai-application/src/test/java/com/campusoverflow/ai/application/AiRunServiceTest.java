package com.campusoverflow.ai.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.ai.domain.AnswerDraft;
import com.campusoverflow.ai.domain.AnswerDraftRepository;
import com.campusoverflow.ai.domain.AiRun;
import com.campusoverflow.ai.domain.AiRunRepository;
import com.campusoverflow.ai.domain.AiRunStatus;
import com.campusoverflow.ai.domain.CourseChunkLookup;
import com.campusoverflow.ai.domain.DraftStatus;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.qa.api.AnswerRef;
import com.campusoverflow.qa.api.QaQueryApi;
import com.campusoverflow.qa.api.QuestionRef;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AiRunServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-03T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final Actor STUDENT = new Actor(100, "学生", Role.STUDENT);
    private static final Actor OTHER = new Actor(101, "另一个学生", Role.STUDENT);
    private static final Actor TEACHER = new Actor(1, "老师", Role.TEACHER);
    private static final long COURSE = 20L;
    private static final long QUESTION = 10L;

    private static class InMemoryRuns implements AiRunRepository {
        final Map<Long, AiRun> db = new HashMap<>();
        long seq = 1;

        @Override
        public AiRun save(AiRun run) {
            AiRun stored = run.id() == 0
                    ? AiRun.reconstitute(seq++, run.questionId(), run.questionVersion(), run.courseId(),
                            run.requesterId(), run.status(), run.idempotencyKey(), run.createdAt())
                    : run;
            db.put(stored.id(), stored);
            return stored;
        }

        @Override public Optional<AiRun> findById(long id) { return Optional.ofNullable(db.get(id)); }

        @Override
        public Optional<AiRun> findByIdempotencyKey(String key) {
            return db.values().stream().filter(r -> r.idempotencyKey().equals(key)).findFirst();
        }

        @Override
        public List<AiRun> findHistory(long questionId, long questionVersion, long requesterId) {
            return db.values().stream()
                    .filter(r -> r.questionId() == questionId && r.questionVersion() == questionVersion
                            && r.requesterId() == requesterId)
                    .toList();
        }

        @Override
        public long countByQuestionAndRequester(long questionId, long requesterId) {
            return db.values().stream()
                    .filter(r -> r.questionId() == questionId && r.requesterId() == requesterId)
                    .count();
        }

        @Override
        public List<AiRun> findRunningCreatedBefore(java.time.Instant createdBefore, int limit) {
            return db.values().stream()
                    .filter(r -> r.status() == AiRunStatus.RUNNING && r.createdAt().isBefore(createdBefore))
                    .sorted(java.util.Comparator.comparingLong(AiRun::id))
                    .limit(limit)
                    .toList();
        }
    }

    private static class InMemoryDrafts implements AnswerDraftRepository {
        final Map<Long, AnswerDraft> db = new HashMap<>();
        long seq = 1;

        @Override
        public AnswerDraft save(AnswerDraft draft) {
            AnswerDraft stored = draft.id() == 0
                    ? AnswerDraft.reconstitute(seq++, draft.runId(), draft.questionId(), draft.content(),
                            draft.citationsJson(), draft.evidenceVersion(), draft.status(), draft.createdAt())
                    : draft;
            db.put(stored.id(), stored);
            return stored;
        }

        @Override public Optional<AnswerDraft> findById(long id) { return Optional.ofNullable(db.get(id)); }

        @Override public Optional<AnswerDraft> findByRunId(long runId) {
            return db.values().stream().filter(d -> d.runId() == runId).findFirst();
        }

        @Override public List<AnswerDraft> findApprovedCitingChunks(Collection<Long> chunkIds) {
            return List.of();
        }
    }

    private static class StubIdentity implements IdentityApi {
        boolean member = true;
        boolean manage = false;

        @Override public Optional<com.campusoverflow.identity.api.UserSummary> findUser(long id) { return Optional.empty(); }
        @Override public Map<Long, com.campusoverflow.identity.api.UserSummary> findUsers(Collection<Long> ids) { return Map.of(); }
        @Override public Optional<com.campusoverflow.identity.api.UserSummary> findByDisplayName(String n) { return Optional.empty(); }
        @Override public Optional<com.campusoverflow.identity.api.CourseSummary> findCourse(long id) { return Optional.empty(); }
        @Override public boolean canManageCourse(long userId, Long courseId) { return manage; }
        @Override public boolean isCourseMember(long userId, long courseId) { return member; }
        @Override public List<Long> joinedCourseIds(long userId) { return List.of(); }
    }

    private static class StubQa implements QaQueryApi {
        long version = 1L;
        boolean deleted = false;
        Long courseId = COURSE;

        @Override
        public Optional<QuestionRef> findQuestion(long questionId) {
            return Optional.of(new QuestionRef(questionId, 99L, courseId, "问题", null, deleted, version));
        }

        @Override public List<AnswerRef> findEndorsedAnswers(long questionId) { return List.of(); }
    }

    private static class StubChunks implements CourseChunkLookup {
        boolean expired = false;

        /** 模拟：课程 20 下存在块 1,2,3。 */
        @Override
        public boolean allBelongToCourse(Collection<Long> chunkIds, long course) {
            return course == COURSE && chunkIds.stream().allMatch(id -> id >= 1 && id <= 3);
        }

        @Override
        public boolean allUsableBelongToCourse(Collection<Long> chunkIds, long course) {
            return !expired && allBelongToCourse(chunkIds, course);
        }
    }

    /** 计费测试桩：记录每次扣费；insufficient 时抛 REP-1002。 */
    private static class StubReputation implements com.campusoverflow.reputation.api.ReputationApi {
        int balance = 10_000;
        int chargedTimes;
        int totalCharged;
        boolean insufficient;

        @Override
        public com.campusoverflow.reputation.api.ReputationSummary summary(long userId) {
            return new com.campusoverflow.reputation.api.ReputationSummary(userId, 0);
        }

        @Override
        public Map<Long, Integer> reputations(Collection<Long> userIds) {
            return Map.of();
        }

        @Override
        public boolean consumePoints(long userId, int points, String commandId, String refType, long refId) {
            if (insufficient) {
                throw new BusinessRuleException("REP-1002", "可用积分不足");
            }
            chargedTimes++;
            totalCharged += points;
            balance -= points;
            return true;
        }

        @Override
        public int availablePoints(long userId) {
            return balance;
        }
    }

    private static AiRunService service(InMemoryRuns runs, InMemoryDrafts drafts, StubIdentity identity,
                                        StubQa qa) {
        return new AiRunService(runs, drafts, new StubChunks(), identity, qa, CLOCK);
    }

    private static AiRunService service(InMemoryRuns runs, InMemoryDrafts drafts, StubIdentity identity,
                                        StubQa qa, StubChunks chunks) {
        return new AiRunService(runs, drafts, chunks, identity, qa, CLOCK);
    }

    @Test
    void enqueueCreatesQueuedRunWithSequentialIdempotencyKeys() {
        InMemoryRuns runs = new InMemoryRuns();
        AiRunService service = service(runs, new InMemoryDrafts(), new StubIdentity(), new StubQa());

        AiRunView view = service.enqueue(STUDENT, QUESTION);
        assertThat(view.status()).isEqualTo("QUEUED");
        assertThat(view.questionVersion()).isEqualTo(1L);
        assertThat(view.idempotencyKey()).isEqualTo("10:1:100");

        // B15：取消生成限制，同问题版本再次请求会生成新的序号键，不再 409
        AiRunView second = service.enqueue(STUDENT, QUESTION);
        assertThat(second.status()).isEqualTo("QUEUED");
        assertThat(second.idempotencyKey()).isEqualTo("10:1:100:r2");
    }

    @Test
    void enqueueAllowsRegenerationRegardlessOfPriorStatus() {
        InMemoryRuns runs = new InMemoryRuns();
        AiRunService service = service(runs, new InMemoryDrafts(), new StubIdentity(), new StubQa());

        long first = service.enqueue(STUDENT, QUESTION).id();
        service.markRunning(first);
        service.fail(first);

        // 失败后可重试：放行，键带序号后缀
        AiRunView retry = service.enqueue(STUDENT, QUESTION);
        assertThat(retry.status()).isEqualTo("QUEUED");
        assertThat(retry.idempotencyKey()).isEqualTo("10:1:100:r2");

        // B15：进行中任务也允许再次生成（键继续递增）
        AiRunView third = service.enqueue(STUDENT, QUESTION);
        assertThat(third.idempotencyKey()).isEqualTo("10:1:100:r3");

        // B15：已产出（证据不足）同样不再阻塞
        service.markRunning(retry.id());
        service.insufficientEvidence(retry.id());
        AiRunView fourth = service.enqueue(STUDENT, QUESTION);
        assertThat(fourth.idempotencyKey()).isEqualTo("10:1:100:r4");
    }

    @Test
    void enqueueRequiresMembershipAndCourseQuestion() {
        StubIdentity identity = new StubIdentity();
        identity.member = false;
        assertThatThrownBy(() -> service(new InMemoryRuns(), new InMemoryDrafts(), identity, new StubQa())
                .enqueue(STUDENT, QUESTION)).isInstanceOf(ForbiddenException.class);

        StubQa noCourse = new StubQa();
        noCourse.courseId = null;
        assertThatThrownBy(() -> service(new InMemoryRuns(), new InMemoryDrafts(), new StubIdentity(), noCourse)
                .enqueue(STUDENT, QUESTION)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void submitDraftHappyPathWritesPendingDraft() {
        InMemoryRuns runs = new InMemoryRuns();
        InMemoryDrafts drafts = new InMemoryDrafts();
        AiRunService service = service(runs, drafts, new StubIdentity(), new StubQa());
        long runId = service.enqueue(STUDENT, QUESTION).id();
        service.markRunning(runId);

        service.submitDraft(new SubmitDraftCommand(runId, STUDENT.userId(), "答案[1]",
                List.of(1L, 2L), List.of(1L, 2L, 3L), true));

        assertThat(runs.findById(runId).orElseThrow().status()).isEqualTo(AiRunStatus.SUCCEEDED);
        AnswerDraft draft = drafts.findByRunId(runId).orElseThrow();
        assertThat(draft.status()).isEqualTo(DraftStatus.PENDING);
        assertThat(draft.citationsJson()).isEqualTo("[1,2]");
        assertThat(draft.evidenceVersion()).isEqualTo("q1");
    }

    @Test
    void submitDraftRejectsActorStatusAndInsufficient() {
        InMemoryRuns runs = new InMemoryRuns();
        AiRunService service = service(runs, new InMemoryDrafts(), new StubIdentity(), new StubQa());
        long runId = service.enqueue(STUDENT, QUESTION).id();
        service.markRunning(runId);

        // 提交者不是请求者
        assertThatThrownBy(() -> service.submitDraft(new SubmitDraftCommand(runId, OTHER.userId(), "x",
                List.of(1L), List.of(1L), true))).isInstanceOf(ForbiddenException.class);
        // sufficient=false 不能提交草稿
        assertThatThrownBy(() -> service.submitDraft(new SubmitDraftCommand(runId, STUDENT.userId(), "x",
                List.of(1L), List.of(1L), false))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void submitDraftRejectsOutOfScopeCitationsAndStale() {
        InMemoryRuns runs = new InMemoryRuns();
        StubQa qa = new StubQa();
        AiRunService service = service(runs, new InMemoryDrafts(), new StubIdentity(), qa);
        long runId = service.enqueue(STUDENT, QUESTION).id();
        service.markRunning(runId);

        // 引用块不属于授权证据集
        assertThatThrownBy(() -> service.submitDraft(new SubmitDraftCommand(runId, STUDENT.userId(), "x",
                List.of(1L, 99L), List.of(1L, 2L), true))).isInstanceOf(BusinessRuleException.class);
        // 引用块不在本课程（99 越界）
        assertThatThrownBy(() -> service.submitDraft(new SubmitDraftCommand(runId, STUDENT.userId(), "x",
                List.of(99L), List.of(99L), true))).isInstanceOf(BusinessRuleException.class);

        // 问题版本在推理期间变化 → STALE，任务置 FAILED
        qa.version = 2L;
        assertThatThrownBy(() -> service.submitDraft(new SubmitDraftCommand(runId, STUDENT.userId(), "x",
                List.of(1L), List.of(1L), true))).isInstanceOf(BusinessRuleException.class);
        assertThat(runs.findById(runId).orElseThrow().status()).isEqualTo(AiRunStatus.FAILED);
    }

    @Test
    void submitDraftRejectsExpiredSource() {
        InMemoryRuns runs = new InMemoryRuns();
        StubChunks chunks = new StubChunks();
        chunks.expired = true;
        AiRunService service = service(runs, new InMemoryDrafts(), new StubIdentity(), new StubQa(), chunks);
        long runId = service.enqueue(STUDENT, QUESTION).id();
        service.markRunning(runId);

        assertThatThrownBy(() -> service.submitDraft(new SubmitDraftCommand(runId, STUDENT.userId(), "x",
                List.of(1L), List.of(1L), true))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void insufficientEvidenceAndFailTerminateWithoutDraft() {
        InMemoryRuns runs = new InMemoryRuns();
        InMemoryDrafts drafts = new InMemoryDrafts();
        AiRunService service = service(runs, drafts, new StubIdentity(), new StubQa());

        long a = service.enqueue(STUDENT, QUESTION).id();
        service.markRunning(a);
        service.insufficientEvidence(a);
        assertThat(runs.findById(a).orElseThrow().status()).isEqualTo(AiRunStatus.INSUFFICIENT_EVIDENCE);
        assertThat(drafts.findByRunId(a)).isEmpty();

        // 另一个任务：用不同版本制造不同幂等键
        StubQa qa2 = new StubQa();
        InMemoryRuns runs2 = new InMemoryRuns();
        AiRunService service2 = service(runs2, new InMemoryDrafts(), new StubIdentity(), qa2);
        long b = service2.enqueue(STUDENT, QUESTION).id();
        service2.markRunning(b);
        service2.fail(b);
        assertThat(runs2.findById(b).orElseThrow().status()).isEqualTo(AiRunStatus.FAILED);
    }

    @Test
    void getIsScopedToRequesterOrCourseManager() {
        AiRunService service = service(new InMemoryRuns(), new InMemoryDrafts(), new StubIdentity(), new StubQa());
        long runId = service.enqueue(STUDENT, QUESTION).id();

        assertThat(service.get(STUDENT, runId).id()).isEqualTo(runId);
        assertThatThrownBy(() -> service.get(OTHER, runId)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.get(STUDENT, 999)).isInstanceOf(NotFoundException.class);
    }

    /** B10-2：B09 的两种终态必须在同一流程里登记审核任务。 */
    @Test
    void terminalStatesEnqueueReviewTasks() {
        InMemoryRuns runs = new InMemoryRuns();
        RecordingEnqueuer enqueuer = new RecordingEnqueuer();
        AiRunService service = new AiRunService(runs, new InMemoryDrafts(), new StubChunks(),
                new StubIdentity(), new StubQa(), CLOCK, enqueuer);
        long a = service.enqueue(STUDENT, QUESTION).id();
        service.markRunning(a);
        service.submitDraft(new SubmitDraftCommand(a, STUDENT.userId(), "答案[1]",
                List.of(1L), List.of(1L, 2L), true));
        assertThat(enqueuer.drafts).isEqualTo(1);

        InMemoryRuns runs2 = new InMemoryRuns();
        AiRunService service2 = new AiRunService(runs2, new InMemoryDrafts(), new StubChunks(),
                new StubIdentity(), new StubQa(), CLOCK, enqueuer);
        long b = service2.enqueue(STUDENT, QUESTION).id();
        service2.markRunning(b);
        service2.insufficientEvidence(b);
        assertThat(enqueuer.insufficient).isEqualTo(1);
        assertThat(enqueuer.drafts).isEqualTo(1);
    }

    /** B15：每个问题前 3 次免费，第 4 次起每次扣 5 积分；累计跨版本。 */
    @Test
    void billingFirstThreeFreeThenChargePerRun() {
        InMemoryRuns runs = new InMemoryRuns();
        StubReputation reputation = new StubReputation();
        AiRunService service = new AiRunService(runs, new InMemoryDrafts(), new StubChunks(),
                new StubIdentity(), new StubQa(), CLOCK, NO_OP, reputation);

        service.enqueue(STUDENT, QUESTION); // 1st free
        service.enqueue(STUDENT, QUESTION); // 2nd free
        service.enqueue(STUDENT, QUESTION); // 3rd free
        assertThat(reputation.chargedTimes).isZero();

        service.enqueue(STUDENT, QUESTION); // 4th → 5 points
        assertThat(reputation.chargedTimes).isEqualTo(1);
        assertThat(reputation.totalCharged).isEqualTo(5);

        service.enqueue(STUDENT, QUESTION); // 5th → 5 points
        assertThat(reputation.chargedTimes).isEqualTo(2);
        assertThat(reputation.totalCharged).isEqualTo(10);

        AiQuotaView quota = service.quota(STUDENT, QUESTION);
        assertThat(quota.usedAttempts()).isEqualTo(5L);
        assertThat(quota.freeRemaining()).isZero();
        assertThat(quota.nextCost()).isEqualTo(5);
        assertThat(quota.pointsBalance()).isEqualTo(10_000 - 10);
    }

    /** B15：累计次数跨版本；不同版本也计入同一问题的免费额度。 */
    @Test
    void billingCountsAttemptsAcrossVersions() {
        InMemoryRuns runs = new InMemoryRuns();
        StubReputation reputation = new StubReputation();
        StubQa qa = new StubQa();
        AiRunService service = new AiRunService(runs, new InMemoryDrafts(), new StubChunks(),
                new StubIdentity(), qa, CLOCK, NO_OP, reputation);

        service.enqueue(STUDENT, QUESTION); // v1, 1st free
        qa.version = 2L;
        service.enqueue(STUDENT, QUESTION); // v2, 2nd free
        qa.version = 3L;
        service.enqueue(STUDENT, QUESTION); // v3, 3rd free
        assertThat(reputation.chargedTimes).isZero();
        qa.version = 4L;
        service.enqueue(STUDENT, QUESTION); // v4, 4th → charged
        assertThat(reputation.chargedTimes).isEqualTo(1);
    }

    /** B15：余额不足时直接拒绝且不落任务。 */
    @Test
    void billingRejectsWhenPointsInsufficient() {
        InMemoryRuns runs = new InMemoryRuns();
        StubReputation reputation = new StubReputation();
        reputation.insufficient = true;
        AiRunService service = new AiRunService(runs, new InMemoryDrafts(), new StubChunks(),
                new StubIdentity(), new StubQa(), CLOCK, NO_OP, reputation);

        service.enqueue(STUDENT, QUESTION);
        service.enqueue(STUDENT, QUESTION);
        service.enqueue(STUDENT, QUESTION);
        assertThatThrownBy(() -> service.enqueue(STUDENT, QUESTION))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("积分不足");
        // 第 4 次被拒，未落库
        assertThat(runs.countByQuestionAndRequester(QUESTION, STUDENT.userId())).isEqualTo(3L);
    }

    private static final ReviewTaskEnqueuer NO_OP = new ReviewTaskEnqueuer() {
        @Override
        public void enqueueDraft(long draftId, long courseId, long questionId, long runId, Instant now) {
        }

        @Override
        public void enqueueInsufficientEvidence(long courseId, long questionId, long runId, Instant now) {
        }
    };

    private static class RecordingEnqueuer implements ReviewTaskEnqueuer {
        int drafts;
        int insufficient;

        @Override
        public void enqueueDraft(long draftId, long courseId, long questionId, long runId, Instant now) {
            drafts++;
        }

        @Override
        public void enqueueInsufficientEvidence(long courseId, long questionId, long runId, Instant now) {
            insufficient++;
        }
    }
}
