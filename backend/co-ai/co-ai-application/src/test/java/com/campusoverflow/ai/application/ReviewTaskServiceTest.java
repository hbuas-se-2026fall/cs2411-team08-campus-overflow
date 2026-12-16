package com.campusoverflow.ai.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.ai.api.event.ContentModerationRequestedEvent;
import com.campusoverflow.ai.domain.AiRun;
import com.campusoverflow.ai.domain.AiRunRepository;
import com.campusoverflow.ai.domain.AiRunStatus;
import com.campusoverflow.ai.domain.AnswerDraft;
import com.campusoverflow.ai.domain.AnswerDraftRepository;
import com.campusoverflow.ai.domain.CourseChunkLookup;
import com.campusoverflow.ai.domain.DraftRevision;
import com.campusoverflow.ai.domain.DraftStatus;
import com.campusoverflow.ai.domain.ReviewActionRecord;
import com.campusoverflow.ai.domain.ReviewActionType;
import com.campusoverflow.ai.domain.ReviewTask;
import com.campusoverflow.ai.domain.ReviewTaskQuery;
import com.campusoverflow.ai.domain.ReviewTaskReason;
import com.campusoverflow.ai.domain.ReviewTaskRepository;
import com.campusoverflow.ai.domain.ReviewTaskStatus;
import com.campusoverflow.ai.domain.Report;
import com.campusoverflow.ai.domain.ReportReasonType;
import com.campusoverflow.ai.domain.ReportRepository;
import com.campusoverflow.ai.domain.ReportStatus;
import com.campusoverflow.ai.domain.ReportTargetType;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.qa.api.AiAnswerOrigin;
import com.campusoverflow.qa.api.AiAnswerPublishApi;
import com.campusoverflow.qa.api.AiAnswerPublishCommand;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ConflictException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.event.IntegrationEvent;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ReviewTaskServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final long COURSE = 20L;
    private static final long QUESTION = 10L;
    private static final Actor TEACHER = new Actor(9, "老师", Role.TEACHER);
    private static final Actor STUDENT = new Actor(100, "学生", Role.STUDENT);
    private static final Actor OUTSIDER = new Actor(77, "路人", Role.STUDENT);

    private static class Fixture {
        final InMemoryTasks tasks = new InMemoryTasks();
        final InMemoryDrafts drafts = new InMemoryDrafts();
        final InMemoryRuns runs = new InMemoryRuns();
        final StubChunks chunks = new StubChunks();
        final StubIdentity identity = new StubIdentity();
        final StubPublish publish = new StubPublish();
        final StubPublisher publisher = new StubPublisher();
        final StubReports reports = new StubReports();
        final ReviewTaskService service = new ReviewTaskService(tasks, drafts, runs, chunks, identity,
                publish, publisher, reports, CLOCK);

        long prepareDraftTask(String citations) {
            AnswerDraft draft = drafts.save(AnswerDraft.pending(0, 5, QUESTION, "AI 草稿正文", citations,
                    "q1", NOW));
            return tasks.save(ReviewTask.open(0, COURSE, QUESTION, draft.id(), 5L,
                    ReviewTaskReason.AI_DRAFT, NOW)).id();
        }

        long draftIdOf(long taskId) {
            return tasks.db.get(taskId).draftId();
        }

        long prepareReportTask() {
            Report report = reports.save(Report.open(0, COURSE, QUESTION, ReportTargetType.ANSWER, 5001L,
                    STUDENT.userId(), ReportReasonType.WRONG, "答案有误", NOW));
            return tasks.save(ReviewTask.open(0, COURSE, QUESTION, null, null,
                    ReviewTaskReason.REPORT, "REPORT", report.id(), NOW)).id();
        }
    }

    @Test
    void approvePublishesAiAssistedAnswerAndClosesEverything() {
        Fixture f = new Fixture();
        long taskId = f.prepareDraftTask("[1,2]");
        f.service.claim(TEACHER, taskId, 0L);

        ReviewResultView result = f.service.act(TEACHER, taskId,
                new ReviewActionCommand(ReviewActionType.EDIT_AND_APPROVE, 1L, "教师修订后的正文", "核对无误"));

        assertThat(result.publishedAnswerId()).isEqualTo(5001L);
        assertThat(result.status()).isEqualTo("RESOLVED");
        assertThat(result.version()).isEqualTo(2L);
        assertThat(f.tasks.db.get(taskId).status()).isEqualTo(ReviewTaskStatus.RESOLVED);
        assertThat(f.drafts.findById(f.draftIdOf(taskId)).orElseThrow().status())
                .isEqualTo(DraftStatus.APPROVED);
        assertThat(f.publish.commands).hasSize(1);
        AiAnswerPublishCommand cmd = f.publish.commands.get(0);
        assertThat(cmd.reviewerId()).isEqualTo(TEACHER.userId());
        assertThat(cmd.questionId()).isEqualTo(QUESTION);
        assertThat(cmd.content()).isEqualTo("教师修订后的正文");
        assertThat(cmd.origin()).isEqualTo(AiAnswerOrigin.REVIEWER_EDITED);
        assertThat(cmd.aiDraftId()).isEqualTo(f.draftIdOf(taskId));
        assertThat(cmd.occurredAt()).isEqualTo(NOW);
        assertThat(f.tasks.revisions).hasSize(1);
        assertThat(f.tasks.revisions.get(0).originalContent()).isEqualTo("AI 草稿正文");
        assertThat(f.tasks.revisions.get(0).revisedContent()).isEqualTo("教师修订后的正文");
        assertThat(f.tasks.revisions.get(0).reviewerId()).isEqualTo(TEACHER.userId());
        assertThat(f.tasks.revisions.get(0).publishedAnswerId()).isEqualTo(5001L);
        assertThat(f.tasks.actions).extracting(ReviewActionRecord::action)
                .containsExactly(ReviewActionType.CLAIM, ReviewActionType.EDIT_AND_APPROVE);
    }

    @Test
    void approveWithoutRevisionUsesOriginalDraftContent() {
        Fixture f = new Fixture();
        long taskId = f.prepareDraftTask("[1]");
        f.service.claim(TEACHER, taskId, 0L);
        f.service.act(TEACHER, taskId, new ReviewActionCommand(ReviewActionType.APPROVE, 1L, null, null));
        assertThat(f.publish.commands.get(0).content()).isEqualTo("AI 草稿正文");
        assertThat(f.publish.commands.get(0).origin()).isEqualTo(AiAnswerOrigin.DRAFT_UNCHANGED);
        assertThat(f.tasks.revisions.get(0).revisedContent()).isEqualTo("AI 草稿正文");
    }

    /** B14-1：编辑器往返只改换行/行尾空格，不该被当成教师修订，否则 AI 参考区又会空掉。 */
    @Test
    void editAndApproveWithOnlyWhitespaceDifferenceStaysAiSource() {
        Fixture f = new Fixture();
        long taskId = f.prepareDraftTask("[1]");
        f.service.claim(TEACHER, taskId, 0L);

        f.service.act(TEACHER, taskId,
                new ReviewActionCommand(ReviewActionType.EDIT_AND_APPROVE, 1L, "AI 草稿正文  \r\n", "没改内容"));

        AiAnswerPublishCommand cmd = f.publish.commands.get(0);
        assertThat(cmd.origin()).isEqualTo(AiAnswerOrigin.DRAFT_UNCHANGED);
        assertThat(cmd.content()).isEqualTo("AI 草稿正文  \r\n");   // 正文原样下发，来源另标
    }

    @Test
    void duplicateReviewIsRejectedBeforePublishingAgain() {
        Fixture f = new Fixture();
        long taskId = f.prepareDraftTask("[1,2]");
        f.service.claim(TEACHER, taskId, 0L);
        f.service.act(TEACHER, taskId, new ReviewActionCommand(ReviewActionType.APPROVE, 1L, null, null));

        assertThatThrownBy(() -> f.service.act(TEACHER, taskId,
                new ReviewActionCommand(ReviewActionType.APPROVE, 1L, null, null)))
                .isInstanceOf(ConflictException.class);
        assertThat(f.publish.commands).hasSize(1);
        assertThat(f.tasks.actions).hasSize(2);
    }

    @Test
    void crossCourseReviewerCannotQueueClaimOrAct() {
        Fixture f = new Fixture();
        f.identity.manage = false;
        long taskId = f.prepareDraftTask("[1,2]");

        assertThatThrownBy(() -> f.service.queue(OUTSIDER, COURSE,
                new ReviewTaskFilter(null, null, null, null), new PageRequest(1, 20)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> f.service.detail(TEACHER, taskId)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> f.service.claim(TEACHER, taskId, 0L)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> f.service.act(TEACHER, taskId,
                new ReviewActionCommand(ReviewActionType.APPROVE, 0L, null, null)))
                .isInstanceOf(ForbiddenException.class);
        assertThat(f.publish.commands).isEmpty();
    }

    @Test
    void rejectMarksDraftRejectedAndNeverPublishes() {
        Fixture f = new Fixture();
        long taskId = f.prepareDraftTask("[1,2]");
        f.service.claim(TEACHER, taskId, 0L);

        ReviewResultView result = f.service.act(TEACHER, taskId,
                new ReviewActionCommand(ReviewActionType.REJECT, 1L, null, "引用已过期"));

        assertThat(result.status()).isEqualTo("RESOLVED");
        assertThat(result.publishedAnswerId()).isNull();
        assertThat(f.drafts.findById(f.draftIdOf(taskId)).orElseThrow().status())
                .isEqualTo(DraftStatus.REJECTED);
        assertThat(f.publish.commands).isEmpty();
        assertThat(f.tasks.revisions).isEmpty();
        assertThat(f.tasks.db.get(taskId).comment()).isEqualTo("引用已过期");
        assertThat(f.tasks.actions).extracting(ReviewActionRecord::action)
                .containsExactly(ReviewActionType.CLAIM, ReviewActionType.REJECT);
    }

    @Test
    void expiredCitationsBlockPublishing() {
        Fixture f = new Fixture();
        f.chunks.expired = true;
        long taskId = f.prepareDraftTask("[1,2]");
        f.service.claim(TEACHER, taskId, 0L);

        assertThatThrownBy(() -> f.service.act(TEACHER, taskId,
                new ReviewActionCommand(ReviewActionType.APPROVE, 1L, null, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(f.publish.commands).isEmpty();
        assertThat(f.drafts.findById(f.draftIdOf(taskId)).orElseThrow().status())
                .isEqualTo(DraftStatus.PENDING);
    }

    @Test
    void nonDraftTaskCannotPublishAnswer() {
        Fixture f = new Fixture();
        long taskId = f.tasks.save(ReviewTask.open(0, COURSE, QUESTION, null, 5L,
                ReviewTaskReason.INSUFFICIENT_EVIDENCE, NOW)).id();
        f.service.claim(TEACHER, taskId, 0L);
        assertThatThrownBy(() -> f.service.act(TEACHER, taskId,
                new ReviewActionCommand(ReviewActionType.APPROVE, 1L, null, null)))
                .isInstanceOf(BusinessRuleException.class);
        ReviewTaskDetailView detail = f.service.detail(TEACHER, taskId);
        assertThat(detail.draftContent()).isNull();
    }

    @Test
    void queueAndDetailRespectFilters() {
        Fixture f = new Fixture();
        long taskId = f.prepareDraftTask("[1,2]");
        PageResult<ReviewTaskView> page = f.service.queue(TEACHER, COURSE,
                new ReviewTaskFilter(ReviewTaskStatus.OPEN, ReviewTaskReason.AI_DRAFT, 5, null),
                new PageRequest(1, 10));
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items().get(0).status()).isEqualTo("OPEN");

        PageResult<ReviewTaskView> waited = f.service.queue(TEACHER, COURSE,
                new ReviewTaskFilter(null, null, null, 1), new PageRequest(1, 10));
        assertThat(waited.total()).isZero();

        ReviewTaskDetailView detail = f.service.detail(TEACHER, taskId);
        assertThat(detail.draftContent()).isEqualTo("AI 草稿正文");
        assertThat(detail.citationsJson()).isEqualTo("[1,2]");
        assertThat(detail.evidenceVersion()).isEqualTo("q1");
        assertThat(detail.draftStatus()).isEqualTo("PENDING");
    }

    @Test
    void feedbackRequiresPublishedAnswerAndMergesDuplicates() {
        Fixture f = new Fixture();
        f.runs.save(AiRun.reconstitute(5, QUESTION, 1, COURSE, STUDENT.userId(),
                AiRunStatus.SUCCEEDED, "k5", NOW));
        AnswerDraft draft = f.drafts.save(AnswerDraft.pending(0, 5, QUESTION, "x", "[1]", "q1", NOW));
        draft.approve();
        f.drafts.save(draft);

        long id1 = f.service.feedback(STUDENT, 5, "答案有误");
        long id2 = f.service.feedback(STUDENT, 5, "再次反馈");
        assertThat(id1).isEqualTo(id2);
        assertThat(f.tasks.db.get(id1).reason()).isEqualTo(ReviewTaskReason.AI_FEEDBACK);
        assertThat(f.tasks.actions).hasSize(1);

        f.runs.save(AiRun.reconstitute(6, QUESTION, 1, COURSE, STUDENT.userId(),
                AiRunStatus.SUCCEEDED, "k6", NOW));
        f.drafts.save(AnswerDraft.pending(0, 6, QUESTION, "x", "[1]", "q1", NOW));
        assertThatThrownBy(() -> f.service.feedback(STUDENT, 6, "未发布"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void enqueueHooksAreIdempotent() {
        Fixture f = new Fixture();
        f.service.enqueueDraft(7L, COURSE, QUESTION, 5L, NOW);
        f.service.enqueueDraft(7L, COURSE, QUESTION, 5L, NOW);
        f.service.enqueueInsufficientEvidence(COURSE, QUESTION, 5L, NOW);
        f.service.enqueueInsufficientEvidence(COURSE, QUESTION, 5L, NOW);
        assertThat(f.tasks.db).hasSize(2);
    }

    @Test
    void reportTaskHideResolvesTaskAndReportAndPublishesModerationEvent() {
        Fixture f = new Fixture();
        long taskId = f.prepareReportTask();
        f.service.claim(TEACHER, taskId, 0L);

        ReviewResultView result = f.service.act(TEACHER, taskId,
                new ReviewActionCommand(ReviewActionType.HIDE, 1L, null, "确认广告，隐藏"));

        assertThat(result.status()).isEqualTo("RESOLVED");
        assertThat(f.tasks.db.get(taskId).status()).isEqualTo(ReviewTaskStatus.RESOLVED);
        assertThat(f.reports.db.get(f.tasks.db.get(taskId).sourceId()).status())
                .isEqualTo(ReportStatus.RESOLVED);
        assertThat(f.publisher.events).hasSize(1);
        ContentModerationRequestedEvent event = (ContentModerationRequestedEvent) f.publisher.events.get(0);
        assertThat(event.action()).isEqualTo("HIDE");
        assertThat(event.targetType()).isEqualTo("ANSWER");
        assertThat(event.targetId()).isEqualTo(5001L);
        assertThat(f.tasks.actions).extracting(ReviewActionRecord::action)
                .containsExactly(ReviewActionType.CLAIM, ReviewActionType.HIDE);
    }

    @Test
    void reportTaskKeepDismissesReportWithoutEvent() {
        Fixture f = new Fixture();
        long taskId = f.prepareReportTask();
        f.service.claim(TEACHER, taskId, 0L);

        ReviewResultView result = f.service.act(TEACHER, taskId,
                new ReviewActionCommand(ReviewActionType.MODERATE_KEEP, 1L, null, "内容无误，维持"));

        assertThat(result.status()).isEqualTo("DISMISSED");
        assertThat(f.reports.db.get(f.tasks.db.get(taskId).sourceId()).status())
                .isEqualTo(ReportStatus.DISMISSED);
        assertThat(f.publisher.events).isEmpty();
    }

    @Test
    void requestInfoAndReopenFlowAdvancesVersion() {
        Fixture f = new Fixture();
        long taskId = f.prepareReportTask();
        f.service.claim(TEACHER, taskId, 0L);

        ReviewResultView waiting = f.service.requestInfo(TEACHER, taskId, 1L, "请补充截图");
        assertThat(waiting.status()).isEqualTo("WAITING_INFO");
        assertThat(waiting.version()).isEqualTo(2L);

        ReviewResultView reopened = f.service.reopen(TEACHER, taskId, 2L);
        assertThat(reopened.status()).isEqualTo("IN_PROGRESS");
        assertThat(reopened.version()).isEqualTo(3L);
        assertThat(f.tasks.actions).extracting(ReviewActionRecord::action)
                .containsExactly(ReviewActionType.CLAIM, ReviewActionType.REQUEST_INFO, ReviewActionType.REOPEN);
    }

    @Test
    void sourceInvalidTaskRestorePublishesAnswerModerationEvent() {
        Fixture f = new Fixture();
        long taskId = f.tasks.save(ReviewTask.open(0, COURSE, QUESTION, null, null,
                ReviewTaskReason.SOURCE_INVALID, "ANSWER", 5001L, NOW)).id();
        f.service.claim(TEACHER, taskId, 0L);

        f.service.act(TEACHER, taskId,
                new ReviewActionCommand(ReviewActionType.RESTORE, 1L, null, "来源已重新核验，恢复"));

        ContentModerationRequestedEvent event = (ContentModerationRequestedEvent) f.publisher.events.get(0);
        assertThat(event.targetType()).isEqualTo("ANSWER");
        assertThat(event.targetId()).isEqualTo(5001L);
        assertThat(event.action()).isEqualTo("RESTORE");
        assertThat(f.tasks.db.get(taskId).status()).isEqualTo(ReviewTaskStatus.RESOLVED);
    }

    // ---------------- 测试桩 ----------------

    private static ReviewTask copyTask(ReviewTask t, long id) {
        return ReviewTask.reconstitute(id, t.courseId(), t.questionId(), t.draftId(), t.runId(), t.reason(),
                t.priority(), t.status(), t.assigneeId(), t.version(), t.comment(), t.sourceType(),
                t.sourceId(), t.createdAt(), t.updatedAt(), t.resolvedAt());
    }

    private static AnswerDraft copyDraft(AnswerDraft d, long id) {
        return AnswerDraft.reconstitute(id, d.runId(), d.questionId(), d.content(), d.citationsJson(),
                d.evidenceVersion(), d.status(), d.createdAt());
    }

    private static class InMemoryTasks implements ReviewTaskRepository {
        final Map<Long, ReviewTask> db = new LinkedHashMap<>();
        final List<ReviewActionRecord> actions = new ArrayList<>();
        final List<DraftRevision> revisions = new ArrayList<>();
        long seq = 1;

        @Override
        public ReviewTask save(ReviewTask task) {
            ReviewTask stored = copyTask(task, task.id() == 0 ? seq++ : task.id());
            db.put(stored.id(), stored);
            return copyTask(stored, stored.id());
        }

        @Override
        public Optional<ReviewTask> findById(long id) {
            return Optional.ofNullable(db.get(id)).map(t -> copyTask(t, t.id()));
        }

        @Override
        public Optional<ReviewTask> findByDraftId(long draftId) {
            return db.values().stream().filter(t -> t.draftId() != null && t.draftId() == draftId)
                    .findFirst().map(t -> copyTask(t, t.id()));
        }

        @Override
        public Optional<ReviewTask> findOpenByRunAndReason(long runId, ReviewTaskReason reason) {
            return db.values().stream()
                    .filter(t -> t.runId() != null && t.runId() == runId && t.reason() == reason
                            && t.status().isOpen())
                    .findFirst().map(t -> copyTask(t, t.id()));
        }

        @Override
        public Optional<ReviewTask> findOpenBySource(String sourceType, long sourceId, ReviewTaskReason reason) {
            return db.values().stream()
                    .filter(t -> sourceType.equals(t.sourceType()) && Long.valueOf(sourceId).equals(t.sourceId())
                            && t.reason() == reason && t.status().isOpen())
                    .findFirst().map(t -> copyTask(t, t.id()));
        }

        @Override
        public List<ReviewTask> findTimedOut(Collection<ReviewTaskStatus> statuses, Instant before,
                                             int offset, int limit) {
            return db.values().stream()
                    .filter(t -> statuses.contains(t.status()) && t.createdAt().isBefore(before))
                    .sorted(java.util.Comparator.comparingLong(ReviewTask::id))
                    .skip(offset).limit(limit).map(t -> copyTask(t, t.id())).toList();
        }

        @Override
        public boolean existsAction(long taskId, ReviewActionType action, Instant since) {
            return actions.stream().anyMatch(a -> a.taskId() == taskId && a.action() == action
                    && a.createdAt().isAfter(since));
        }

        @Override
        public PageResult<ReviewTask> findQueue(ReviewTaskQuery q, PageRequest page) {
            List<ReviewTask> matched = db.values().stream()
                    .filter(t -> t.courseId() == q.courseId())
                    .filter(t -> q.status() == null || t.status() == q.status())
                    .filter(t -> q.reason() == null || t.reason() == q.reason())
                    .filter(t -> q.minPriority() == null || t.priority() >= q.minPriority())
                    .filter(t -> q.createdBefore() == null || t.createdAt().isBefore(q.createdBefore()))
                    .sorted(Comparator.comparingInt(ReviewTask::priority).reversed()
                            .thenComparingLong(ReviewTask::id))
                    .map(t -> copyTask(t, t.id())).toList();
            int from = Math.min(page.offset(), matched.size());
            int to = Math.min(from + page.size(), matched.size());
            return new PageResult<>(matched.subList(from, to), matched.size(), page.page(), page.size());
        }

        @Override
        public void record(ReviewActionRecord action) {
            actions.add(action);
        }

        @Override
        public DraftRevision save(DraftRevision revision) {
            revisions.add(revision);
            return revision;
        }
    }

    private static class InMemoryDrafts implements AnswerDraftRepository {
        final Map<Long, AnswerDraft> db = new LinkedHashMap<>();
        long seq = 1;

        @Override
        public AnswerDraft save(AnswerDraft draft) {
            AnswerDraft stored = copyDraft(draft, draft.id() == 0 ? seq++ : draft.id());
            db.put(stored.id(), stored);
            return copyDraft(stored, stored.id());
        }

        @Override
        public Optional<AnswerDraft> findById(long id) {
            return Optional.ofNullable(db.get(id)).map(d -> copyDraft(d, d.id()));
        }

        @Override
        public Optional<AnswerDraft> findByRunId(long runId) {
            return db.values().stream().filter(d -> d.runId() == runId).findFirst()
                    .map(d -> copyDraft(d, d.id()));
        }

        @Override
        public List<AnswerDraft> findApprovedCitingChunks(Collection<Long> chunkIds) {
            return List.of();
        }
    }

    private static class InMemoryRuns implements AiRunRepository {
        final Map<Long, AiRun> db = new LinkedHashMap<>();

        @Override
        public AiRun save(AiRun run) {
            db.put(run.id(), run);
            return run;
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

    private static class StubChunks implements CourseChunkLookup {
        boolean expired = false;

        @Override
        public boolean allBelongToCourse(Collection<Long> chunkIds, long course) {
            return course == COURSE && chunkIds.stream().allMatch(id -> id >= 1 && id <= 3);
        }

        @Override
        public boolean allUsableBelongToCourse(Collection<Long> chunkIds, long course) {
            return !expired && allBelongToCourse(chunkIds, course);
        }
    }

    private static class StubIdentity implements IdentityApi {
        boolean manage = true;

        @Override public Optional<com.campusoverflow.identity.api.UserSummary> findUser(long id) {
            return Optional.empty();
        }

        @Override
        public Map<Long, com.campusoverflow.identity.api.UserSummary> findUsers(Collection<Long> ids) {
            return Map.of();
        }

        @Override
        public Optional<com.campusoverflow.identity.api.UserSummary> findByDisplayName(String n) {
            return Optional.empty();
        }

        @Override
        public Optional<com.campusoverflow.identity.api.CourseSummary> findCourse(long id) {
            return Optional.empty();
        }

        @Override public boolean canManageCourse(long userId, Long courseId) { return manage; }
        @Override public boolean isCourseMember(long userId, long courseId) { return true; }
        @Override public List<Long> joinedCourseIds(long userId) { return List.of(); }
    }

    private static class StubPublish implements AiAnswerPublishApi {
        final List<AiAnswerPublishCommand> commands = new ArrayList<>();

        @Override
        public long publish(AiAnswerPublishCommand command) {
            commands.add(command);
            return 5001L;
        }
    }

    private static class StubPublisher implements com.campusoverflow.shared.event.IntegrationEventPublisher {
        final List<IntegrationEvent> events = new ArrayList<>();
        @Override public void publish(IntegrationEvent event) { events.add(event); }
    }

    private static class StubReports implements ReportRepository {
        final Map<Long, Report> db = new LinkedHashMap<>();
        long seq = 1;

        @Override
        public Report save(Report report) {
            Report stored = report.id() == 0
                    ? Report.reconstitute(seq++, report.courseId(), report.questionId(), report.targetType(),
                            report.targetId(), report.reporterId(), report.reasonType(), report.detail(),
                            report.status(), report.mergedCount(), report.reviewTaskId(), report.createdAt(),
                            report.resolvedAt())
                    : report;
            db.put(stored.id(), stored);
            return stored;
        }
        @Override public Optional<Report> findById(long id) { return Optional.ofNullable(db.get(id)); }
        @Override public Optional<Report> findByReviewTaskId(long taskId) { return Optional.empty(); }
        @Override public Optional<Report> findMergeable(ReportTargetType type, long targetId,
                                                         ReportReasonType reason, Instant since) {
            return Optional.empty();
        }
        @Override public PageResult<Report> findByCourse(long courseId, ReportStatus status, PageRequest page) {
            return new PageResult<>(List.of(), 0, page.page(), page.size());
        }
    }
}
