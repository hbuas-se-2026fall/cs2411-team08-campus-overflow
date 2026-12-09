package com.campusoverflow.ai.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.ai.domain.DraftRevision;
import com.campusoverflow.ai.domain.Report;
import com.campusoverflow.ai.domain.ReportReasonType;
import com.campusoverflow.ai.domain.ReportRepository;
import com.campusoverflow.ai.domain.ReportStatus;
import com.campusoverflow.ai.domain.ReportTargetType;
import com.campusoverflow.ai.domain.ReviewActionRecord;
import com.campusoverflow.ai.domain.ReviewActionType;
import com.campusoverflow.ai.domain.ReviewTask;
import com.campusoverflow.ai.domain.ReviewTaskQuery;
import com.campusoverflow.ai.domain.ReviewTaskReason;
import com.campusoverflow.ai.domain.ReviewTaskRepository;
import com.campusoverflow.ai.domain.ReviewTaskStatus;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.qa.api.AnswerRef;
import com.campusoverflow.qa.api.QaQueryApi;
import com.campusoverflow.qa.api.QuestionRef;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ReportServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final Actor STUDENT = new Actor(100, "学生", Role.STUDENT);
    private static final Actor TEACHER = new Actor(9, "老师", Role.TEACHER);
    private static final Actor OUTSIDER = new Actor(77, "路人", Role.STUDENT);

    @Test
    void submitQuestionCreatesReportAndTask() {
        Fixture f = new Fixture();

        ReportView view = f.service.submit(STUDENT, new SubmitReportCommand("QUESTION", 10, 10, "SPAM", "广告"));

        assertThat(view.merged()).isFalse();
        assertThat(view.targetType()).isEqualTo("QUESTION");
        assertThat(view.targetId()).isEqualTo(10);
        assertThat(view.status()).isEqualTo("OPEN");
        assertThat(view.mergedCount()).isEqualTo(1);
        assertThat(view.reviewTaskId()).isNotNull();
        ReviewTask task = f.tasks.db.get(view.reviewTaskId());
        assertThat(task.reason()).isEqualTo(ReviewTaskReason.REPORT);
        assertThat(task.sourceType()).isEqualTo("REPORT");
        assertThat(task.sourceId()).isEqualTo(view.id());
        assertThat(task.questionId()).isEqualTo(10);
    }

    @Test
    void duplicateWithinWindowMergesWithoutNewTask() {
        Fixture f = new Fixture();

        ReportView first = f.service.submit(STUDENT, new SubmitReportCommand("ANSWER", 30, 10, "WRONG", "错"));
        ReportView second = f.service.submit(STUDENT, new SubmitReportCommand("ANSWER", 30, 10, "WRONG", "又错"));

        assertThat(second.merged()).isTrue();
        assertThat(second.id()).isEqualTo(first.id());
        assertThat(second.reviewTaskId()).isEqualTo(first.reviewTaskId());
        assertThat(second.mergedCount()).isEqualTo(2);
        assertThat(second.detail()).isEqualTo("又错");
        assertThat(f.reports.db).hasSize(1);
        assertThat(f.tasks.db).hasSize(1);
    }

    @Test
    void validatesTargetTypeQuestionIdentityAndVisibility() {
        Fixture f = new Fixture();
        assertThatThrownBy(() -> f.service.submit(STUDENT,
                new SubmitReportCommand("COMMENT", 30, 10, "SPAM", "x")))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> f.service.submit(STUDENT,
                new SubmitReportCommand("QUESTION", 999, 10, "SPAM", "x")))
                .isInstanceOf(BusinessRuleException.class);
        f.qa.deleted = true;
        assertThatThrownBy(() -> f.service.submit(STUDENT,
                new SubmitReportCommand("QUESTION", 10, 10, "SPAM", "x")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(f.tasks.db).isEmpty();
    }

    @Test
    void listAndDetailRequireCourseReviewer() {
        Fixture f = new Fixture();
        ReportView view = f.service.submit(STUDENT,
                new SubmitReportCommand("QUESTION", 10, 10, "SPAM", "广告"));

        assertThat(f.service.listByCourse(TEACHER, 20, null, new PageRequest(1, 20)).total()).isEqualTo(1);
        assertThat(f.service.detail(TEACHER, view.id()).id()).isEqualTo(view.id());
        f.identity.manage = false;
        assertThatThrownBy(() -> f.service.listByCourse(TEACHER, 20, null, new PageRequest(1, 20)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> f.service.detail(TEACHER, view.id()))
                .isInstanceOf(ForbiddenException.class);
    }

    private static class Fixture {
        final InMemoryReports reports = new InMemoryReports();
        final InMemoryTasks tasks = new InMemoryTasks();
        final StubQa qa = new StubQa();
        final StubIdentity identity = new StubIdentity();
        final ReportService service = new ReportService(reports, tasks, qa, identity, CLOCK);
    }

    private static class InMemoryReports implements ReportRepository {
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
        @Override public Optional<Report> findByReviewTaskId(long taskId) {
            return db.values().stream().filter(r -> r.reviewTaskId() != null && r.reviewTaskId() == taskId)
                    .findFirst();
        }
        @Override public Optional<Report> findMergeable(ReportTargetType type, long targetId,
                                                         ReportReasonType reason, Instant since) {
            return db.values().stream().filter(r -> r.targetType() == type && r.targetId() == targetId
                            && r.reasonType() == reason && r.status() == ReportStatus.OPEN
                            && r.createdAt().isAfter(since))
                    .max((a, b) -> Long.compare(a.id(), b.id()));
        }
        @Override public PageResult<Report> findByCourse(long courseId, ReportStatus status, PageRequest page) {
            List<Report> matched = db.values().stream().filter(r -> r.courseId() == courseId)
                    .filter(r -> status == null || r.status() == status).toList();
            int from = Math.min(page.offset(), matched.size());
            int to = Math.min(from + page.size(), matched.size());
            return new PageResult<>(matched.subList(from, to), matched.size(), page.page(), page.size());
        }
    }

    private static class InMemoryTasks implements ReviewTaskRepository {
        final Map<Long, ReviewTask> db = new LinkedHashMap<>();
        final List<ReviewActionRecord> actions = new ArrayList<>();
        long seq = 1;

        @Override
        public ReviewTask save(ReviewTask task) {
            ReviewTask stored = task.id() == 0
                    ? ReviewTask.reconstitute(seq++, task.courseId(), task.questionId(), task.draftId(),
                            task.runId(), task.reason(), task.priority(), task.status(), task.assigneeId(),
                            task.version(), task.comment(), task.sourceType(), task.sourceId(), task.createdAt(),
                            task.updatedAt(), task.resolvedAt())
                    : task;
            db.put(stored.id(), stored);
            return stored;
        }
        @Override public Optional<ReviewTask> findById(long id) { return Optional.ofNullable(db.get(id)); }
        @Override public Optional<ReviewTask> findByDraftId(long draftId) { return Optional.empty(); }
        @Override public Optional<ReviewTask> findOpenByRunAndReason(long runId, ReviewTaskReason reason) {
            return Optional.empty();
        }
        @Override public Optional<ReviewTask> findOpenBySource(String type, long id, ReviewTaskReason reason) {
            return Optional.empty();
        }
        @Override public PageResult<ReviewTask> findQueue(ReviewTaskQuery q, PageRequest page) {
            return new PageResult<>(List.of(), 0, page.page(), page.size());
        }
        @Override public List<ReviewTask> findTimedOut(Collection<ReviewTaskStatus> statuses, Instant before,
                                                         int offset, int limit) {
            return List.of();
        }
        @Override public boolean existsAction(long taskId, ReviewActionType action, Instant since) {
            return false;
        }
        @Override public void record(ReviewActionRecord action) { actions.add(action); }
        @Override public DraftRevision save(DraftRevision revision) { return revision; }
    }

    private static class StubQa implements QaQueryApi {
        boolean deleted = false;
        @Override public Optional<QuestionRef> findQuestion(long id) {
            return Optional.of(new QuestionRef(id, 1, 20L, "问题", null, deleted, 1));
        }
        @Override public List<AnswerRef> findEndorsedAnswers(long questionId) { return List.of(); }
    }

    private static class StubIdentity implements IdentityApi {
        boolean manage = true;
        @Override public Optional<com.campusoverflow.identity.api.UserSummary> findUser(long id) {
            return Optional.empty();
        }
        @Override public Map<Long, com.campusoverflow.identity.api.UserSummary> findUsers(Collection<Long> ids) {
            return Map.of();
        }
        @Override public Optional<com.campusoverflow.identity.api.UserSummary> findByDisplayName(String n) {
            return Optional.empty();
        }
        @Override public Optional<com.campusoverflow.identity.api.CourseSummary> findCourse(long id) {
            return Optional.empty();
        }
        @Override public boolean canManageCourse(long userId, Long courseId) { return manage; }
        @Override public boolean isCourseMember(long userId, long courseId) { return true; }
        @Override public List<Long> joinedCourseIds(long userId) { return List.of(); }
    }
}
