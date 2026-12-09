package com.campusoverflow.ai.application;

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
import com.campusoverflow.ai.domain.Report;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.qa.api.AiAnswerOrigin;
import com.campusoverflow.qa.api.AiAnswerPublishApi;
import com.campusoverflow.qa.api.AiAnswerPublishCommand;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.event.EventIds;
import com.campusoverflow.shared.event.IntegrationEventPublisher;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 教师审核队列用例（B10-2）。
 * 硬规则：只有 AI_DRAFT 任务可以发布正式回答；发布答案 + 草稿 APPROVED + 任务 RESOLVED
 * + 修订留痕 + Outbox 事件全部落在同一个本地事务（方案 D6）。重复处理由 expectedVersion 拒绝。
 */
@Service
public class ReviewTaskService implements ReviewTaskEnqueuer {

    private final ReviewTaskRepository tasks;
    private final AnswerDraftRepository drafts;
    private final AiRunRepository runs;
    private final CourseChunkLookup chunkLookup;
    private final IdentityApi identity;
    private final AiAnswerPublishApi publishApi;
    private final IntegrationEventPublisher publisher;
    private final com.campusoverflow.ai.domain.ReportRepository reports;
    private final Clock clock;

    /** 兼容既有测试构造器：不发治理事件、不改举报状态。 */
    public ReviewTaskService(ReviewTaskRepository tasks, AnswerDraftRepository drafts, AiRunRepository runs,
                             CourseChunkLookup chunkLookup, IdentityApi identity, AiAnswerPublishApi publishApi,
                             Clock clock) {
        this(tasks, drafts, runs, chunkLookup, identity, publishApi, event -> { }, null, clock);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public ReviewTaskService(ReviewTaskRepository tasks, AnswerDraftRepository drafts, AiRunRepository runs,
                             CourseChunkLookup chunkLookup, IdentityApi identity, AiAnswerPublishApi publishApi,
                             IntegrationEventPublisher publisher,
                             com.campusoverflow.ai.domain.ReportRepository reports, Clock clock) {
        this.tasks = tasks;
        this.drafts = drafts;
        this.runs = runs;
        this.chunkLookup = chunkLookup;
        this.identity = identity;
        this.publishApi = publishApi;
        this.publisher = publisher;
        this.reports = reports;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void enqueueDraft(long draftId, long courseId, long questionId, long runId, Instant now) {
        if (tasks.findByDraftId(draftId).isPresent()) {
            return;
        }
        tasks.save(ReviewTask.open(0, courseId, questionId, draftId, runId, ReviewTaskReason.AI_DRAFT, now));
    }

    @Override
    @Transactional
    public void enqueueInsufficientEvidence(long courseId, long questionId, long runId, Instant now) {
        if (tasks.findOpenByRunAndReason(runId, ReviewTaskReason.INSUFFICIENT_EVIDENCE).isPresent()) {
            return;
        }
        tasks.save(ReviewTask.open(0, courseId, questionId, null, runId,
                ReviewTaskReason.INSUFFICIENT_EVIDENCE, now));
    }

    /** 教师队列：按课程隔离，支持状态/原因/优先级/等待时间过滤。 */
    @Transactional(readOnly = true)
    public PageResult<ReviewTaskView> queue(Actor actor, long courseId, ReviewTaskFilter filter, PageRequest page) {
        requireReviewer(actor, courseId);
        Instant createdBefore = filter == null || filter.waitingHours() == null
                ? null : clock.instant().minus(filter.waitingHours(), ChronoUnit.HOURS);
        ReviewTaskQuery query = new ReviewTaskQuery(courseId,
                filter == null ? null : filter.status(),
                filter == null ? null : filter.reason(),
                filter == null ? null : filter.minPriority(), createdBefore);
        return tasks.findQueue(query, page).map(this::toView);
    }

    /** 详情含草稿正文与引用，学生不可见。 */
    @Transactional(readOnly = true)
    public ReviewTaskDetailView detail(Actor actor, long taskId) {
        ReviewTask task = requireTask(taskId);
        requireReviewer(actor, task.courseId());
        if (task.draftId() == null) {
            return new ReviewTaskDetailView(toView(task), null, null, null, null);
        }
        AnswerDraft draft = drafts.findById(task.draftId())
                .orElseThrow(() -> new NotFoundException("AI-4013", "草稿不存在"));
        return new ReviewTaskDetailView(toView(task), draft.content(), draft.citationsJson(),
                draft.evidenceVersion(), draft.status().name());
    }

    /** 领取任务，绑定处理人；乐观锁冲突返回 AI-4017。 */
    @Transactional
    public ReviewTaskView claim(Actor actor, long taskId, long expectedVersion) {
        ReviewTask task = requireTask(taskId);
        requireReviewer(actor, task.courseId());
        Instant now = clock.instant();
        task.claim(actor.userId(), expectedVersion, now);
        ReviewTask saved = tasks.save(task);
        tasks.record(ReviewActionRecord.of(taskId, actor.userId(), ReviewActionType.CLAIM, null,
                expectedVersion, now));
        return toView(saved);
    }

    /** 审核处理：通过（可修订）/ 驳回。 */
    @Transactional
    public ReviewResultView act(Actor actor, long taskId, ReviewActionCommand cmd) {
        ReviewTask task = requireTask(taskId);
        requireReviewer(actor, task.courseId());
        Instant now = clock.instant();
        ReviewActionType action = cmd.action();

        if (action == ReviewActionType.REJECT) {
            // 先做版本/领取人/状态校验，冲突时不会触碰草稿
            task.reject(actor.userId(), cmd.expectedVersion(), cmd.comment(), now);
            rejectDraftIfAny(task);
            tasks.save(task);
            tasks.record(ReviewActionRecord.of(taskId, actor.userId(), action, cmd.comment(),
                    cmd.expectedVersion(), now));
            closeReportIfAny(task, true, now);
            return new ReviewResultView(taskId, task.status().name(), task.version(), null);
        }
        if (action == ReviewActionType.HIDE || action == ReviewActionType.RESTORE
                || action == ReviewActionType.MODERATE_KEEP) {
            return moderateGovTask(actor, task, cmd, now);
        }
        if (action != ReviewActionType.APPROVE && action != ReviewActionType.EDIT_AND_APPROVE) {
            throw new BusinessRuleException("AI-4012", "不支持的审核动作：" + action);
        }
        if (!task.reason().canPublishAnswer() || task.draftId() == null) {
            throw new BusinessRuleException("AI-4012", "该任务不是 AI 草稿任务，不能发布回答");
        }

        // 乐观锁与领取人校验前置：重复审核在发布任何内容之前就被拒绝
        task.approve(actor.userId(), cmd.expectedVersion(), now);

        AnswerDraft draft = drafts.findById(task.draftId())
                .orElseThrow(() -> new NotFoundException("AI-4013", "草稿不存在"));
        if (draft.status() != DraftStatus.PENDING) {
            throw new BusinessRuleException("AI-4013", "草稿已处理，不能重复发布");
        }
        // B10-1 来源失效复核：停用/换版后旧块不再可用，拒绝发布过期证据
        List<Long> citations = parseCitations(draft.citationsJson());
        if (citations.isEmpty() || !chunkLookup.allUsableBelongToCourse(citations, task.courseId())) {
            throw new BusinessRuleException("AI-4013", "引用的资料已失效，请重新生成草稿");
        }

        String revised = cmd.revisedContent() == null || cmd.revisedContent().isBlank()
                ? draft.content() : cmd.revisedContent();
        // B14-1：只按内容判定来源，不按动作判定——EDIT_AND_APPROVE 传回同一份正文（编辑器无改动保存）
        // 仍是原样发布，应进「AI 参考」；只有正文真变了才是教师署名的 AI 辅助回答。
        AiAnswerOrigin origin = sameContent(revised, draft.content())
                ? AiAnswerOrigin.DRAFT_UNCHANGED
                : AiAnswerOrigin.REVIEWER_EDITED;
        long publishedAnswerId = publishApi.publish(new AiAnswerPublishCommand(
                task.questionId(), actor.userId(), revised, draft.id(), origin, now));
        draft.approve();
        drafts.save(draft);
        tasks.save(DraftRevision.record(draft.id(), actor.userId(), draft.content(), revised,
                publishedAnswerId, now));
        tasks.save(task);
        tasks.record(ReviewActionRecord.of(taskId, actor.userId(), action, cmd.comment(),
                cmd.expectedVersion(), now));
        return new ReviewResultView(taskId, task.status().name(), task.version(), publishedAnswerId);
    }

    /**
     * B10-3 治理处置：REPORT / SOURCE_INVALID 任务的维持/隐藏/恢复。
     * 只发内容治理事件 + 关闭任务/举报，不改 qa 内容、不发奖励冲正（边界见方案 D1）。
     */
    private ReviewResultView moderateGovTask(Actor actor, ReviewTask task, ReviewActionCommand cmd, Instant now) {
        if (task.reason() != ReviewTaskReason.REPORT && task.reason() != ReviewTaskReason.SOURCE_INVALID) {
            throw new BusinessRuleException("AI-4012", "该任务不支持内容治理处置：" + task.reason());
        }
        ReviewActionType action = cmd.action();
        com.campusoverflow.ai.domain.ReviewTaskStatus terminal =
                action == ReviewActionType.MODERATE_KEEP
                        ? com.campusoverflow.ai.domain.ReviewTaskStatus.DISMISSED
                        : com.campusoverflow.ai.domain.ReviewTaskStatus.RESOLVED;

        // 乐观锁/领取人/状态校验前置；冲突时不发事件
        task.resolve(actor.userId(), cmd.expectedVersion(), terminal, cmd.comment(), now);
        tasks.save(task);
        tasks.record(ReviewActionRecord.of(task.id(), actor.userId(), action, cmd.comment(),
                cmd.expectedVersion(), now));

        if (action == ReviewActionType.HIDE || action == ReviewActionType.RESTORE) {
            String targetType;
            long targetId;
            if (task.reason() == ReviewTaskReason.REPORT && reports != null && task.sourceId() != null) {
                // REPORT 任务的 sourceId 是 ai_report.id，事件必须携带被举报的真实内容目标
                Report report = reports.findById(task.sourceId())
                        .orElseThrow(() -> new NotFoundException("AI-4015", "举报不存在"));
                targetType = report.targetType().name();
                targetId = report.targetId();
            } else {
                // SOURCE_INVALID 任务的 sourceId 就是已发布回答 ID
                targetType = "ANSWER";
                targetId = task.sourceId() == null ? task.questionId() : task.sourceId();
            }
            String eventId = "moderation:" + task.id() + ':' + action.name() + ':' + task.version();
            publisher.publish(new ContentModerationRequestedEvent(eventId, now, targetType, targetId,
                    action.name(), task.id(), actor.userId()));
        }
        closeReportIfAny(task, action == ReviewActionType.MODERATE_KEEP, now);
        return new ReviewResultView(task.id(), task.status().name(), task.version(), null);
    }

    /** B10-3 请求补充：OPEN/IN_PROGRESS → WAITING_INFO，记审计动作。 */
    @Transactional
    public ReviewResultView requestInfo(Actor actor, long taskId, long expectedVersion, String comment) {
        ReviewTask task = requireTask(taskId);
        requireReviewer(actor, task.courseId());
        Instant now = clock.instant();
        task.requestInfo(actor.userId(), expectedVersion, comment, now);
        tasks.save(task);
        tasks.record(ReviewActionRecord.of(taskId, actor.userId(), ReviewActionType.REQUEST_INFO,
                comment, expectedVersion, now));
        return new ReviewResultView(taskId, task.status().name(), task.version(), null);
    }

    /** B10-3 补充到位后重新处理：WAITING_INFO → IN_PROGRESS。 */
    @Transactional
    public ReviewResultView reopen(Actor actor, long taskId, long expectedVersion) {
        ReviewTask task = requireTask(taskId);
        requireReviewer(actor, task.courseId());
        Instant now = clock.instant();
        task.reopen(actor.userId(), expectedVersion, now);
        tasks.save(task);
        tasks.record(ReviewActionRecord.of(taskId, actor.userId(), ReviewActionType.REOPEN,
                null, expectedVersion, now));
        return new ReviewResultView(taskId, task.status().name(), task.version(), null);
    }

    /** 关闭任务来源的举报（若有）：dismiss=true 维持原结果，否则 resolve。 */
    private void closeReportIfAny(ReviewTask task, boolean dismiss, Instant now) {
        if (reports == null || task.sourceType() == null
                || !"REPORT".equals(task.sourceType()) || task.sourceId() == null) {
            return;
        }
        reports.findById(task.sourceId()).ifPresent(report -> {
            if (dismiss) {
                report.dismiss(now);
            } else {
                report.resolve(now);
            }
            reports.save(report);
        });
    }

    /** 学生对已发布答案的反馈：生成 AI_FEEDBACK 任务，不直接改动分数/声誉。 */
    @Transactional
    public long feedback(Actor actor, long runId, String comment) {
        AiRun run = runs.findById(runId)
                .orElseThrow(() -> new NotFoundException("AI-4006", "AI 任务不存在"));
        if (run.requesterId() != actor.userId()) {
            throw new ForbiddenException("AI-4010", "只有任务发起人可以反馈");
        }
        if (run.status() != AiRunStatus.SUCCEEDED) {
            throw new BusinessRuleException("AI-4012", "该任务尚未成功生成草稿");
        }
        AnswerDraft draft = drafts.findByRunId(runId)
                .orElseThrow(() -> new BusinessRuleException("AI-4012", "该任务没有草稿"));
        if (draft.status() != DraftStatus.APPROVED) {
            throw new BusinessRuleException("AI-4012", "回答尚未审核发布，暂不能反馈");
        }
        Instant now = clock.instant();
        Optional<ReviewTask> existing = tasks.findOpenByRunAndReason(runId, ReviewTaskReason.AI_FEEDBACK);
        if (existing.isPresent()) {
            return existing.get().id();
        }
        ReviewTask task = tasks.save(ReviewTask.open(0, run.courseId(), run.questionId(), null, runId,
                ReviewTaskReason.AI_FEEDBACK, now));
        tasks.record(ReviewActionRecord.of(task.id(), actor.userId(), ReviewActionType.FEEDBACK, comment,
                0L, now));
        return task.id();
    }

    private void rejectDraftIfAny(ReviewTask task) {
        if (task.draftId() == null) {
            return;
        }
        drafts.findById(task.draftId()).ifPresent(d -> {
            if (d.status() == DraftStatus.PENDING) {
                d.reject();
                drafts.save(d);
            }
        });
    }

    private ReviewTask requireTask(long id) {
        return tasks.findById(id)
                .orElseThrow(() -> new NotFoundException("AI-4012", "审核任务不存在"));
    }

    private void requireReviewer(Actor actor, long courseId) {
        if (!actor.isAdmin() && !identity.canManageCourse(actor.userId(), courseId)) {
            throw new ForbiddenException("AI-4014", "非课程审核者，无权处理该审核任务");
        }
    }

    /**
     * 正文是否等价：只归一化换行与行尾空白，编辑器往返（CRLF→LF、行尾空格被吞）不算教师修订。
     * 刻意不做 Markdown 语义比较——模型正文与教师正文只要有一个可见字符不同，就算改过。
     */
    private static boolean sameContent(String left, String right) {
        return normalize(left).equals(normalize(right));
    }

    private static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String unified = text.replace("\r\n", "\n").replace('\r', '\n');
        return String.join("\n", unified.lines().map(String::stripTrailing).toList()).strip();
    }

    /** 解析 B09 终审写入的 [1,2] 形式引用数组；不引入 JSON 库到应用层。 */
    private static List<Long> parseCitations(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        String inner = json.trim();
        if (inner.startsWith("[")) {
            inner = inner.substring(1);
        }
        if (inner.endsWith("]")) {
            inner = inner.substring(0, inner.length() - 1);
        }
        if (inner.isBlank()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (String part : inner.split(",")) {
            try {
                ids.add(Long.parseLong(part.trim()));
            } catch (NumberFormatException e) {
                throw new BusinessRuleException("AI-4013", "草稿引用格式非法");
            }
        }
        return ids;
    }

    private ReviewTaskView toView(ReviewTask t) {
        return new ReviewTaskView(t.id(), t.courseId(), t.questionId(), t.draftId(), t.runId(),
                t.sourceType(), t.sourceId(), t.reason().name(), t.priority(), t.status().name(),
                t.assigneeId(), t.version(), t.comment(), t.createdAt(), t.updatedAt(), t.resolvedAt());
    }
}
