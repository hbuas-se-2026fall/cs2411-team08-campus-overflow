package com.campusoverflow.ai.application;

import com.campusoverflow.ai.domain.AnswerDraft;
import com.campusoverflow.ai.domain.AnswerDraftRepository;
import com.campusoverflow.ai.domain.AiRun;
import com.campusoverflow.ai.domain.AiRunRepository;
import com.campusoverflow.ai.domain.AiRunStatus;
import com.campusoverflow.ai.domain.CourseChunkLookup;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.qa.api.QaQueryApi;
import com.campusoverflow.qa.api.QuestionRef;
import com.campusoverflow.reputation.api.ReputationApi;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.security.Actor;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 任务用例（B09）。Java 是业务主脑：持有任务状态机、权限边界与终审权。
 * Python 推理子脑只能通过唯一写入口 submitDraft 提交，由本服务终审后才落草稿。
 * 硬规则：AI 草稿不写 qa_answer、不进学生可见结果、不发任何声誉奖励（B10 审核后才转正）。
 */
@Service
public class AiRunService {

    private final AiRunRepository runs;
    private final AnswerDraftRepository drafts;
    private final CourseChunkLookup chunkLookup;
    private final IdentityApi identity;
    private final QaQueryApi qa;
    private final Clock clock;
    private final ReviewTaskEnqueuer enqueuer;
    private final ReputationApi reputation;

    /** 每个问题前 3 次免费，之后每次 5 积分。 */
    public static final int FREE_QUOTA = 3;
    public static final int POINTS_PER_RUN = 5;

    /** 兼容旧调用（测试桩）：不接审核队列、不计费，B09 行为保持不变。 */
    public AiRunService(AiRunRepository runs, AnswerDraftRepository drafts, CourseChunkLookup chunkLookup,
                        IdentityApi identity, QaQueryApi qa, Clock clock) {
        this(runs, drafts, chunkLookup, identity, qa, clock, NO_OP_ENQUEUER, NO_OP_REPUTATION);
    }

    /** 兼容 B14-2 调用（测试桩）：接审核队列但不计费。 */
    public AiRunService(AiRunRepository runs, AnswerDraftRepository drafts, CourseChunkLookup chunkLookup,
                        IdentityApi identity, QaQueryApi qa, Clock clock, ReviewTaskEnqueuer enqueuer) {
        this(runs, drafts, chunkLookup, identity, qa, clock, enqueuer, NO_OP_REPUTATION);
    }

    @Autowired
    public AiRunService(AiRunRepository runs, AnswerDraftRepository drafts, CourseChunkLookup chunkLookup,
                        IdentityApi identity, QaQueryApi qa, Clock clock, ReviewTaskEnqueuer enqueuer,
                        ReputationApi reputation) {
        this.runs = runs;
        this.drafts = drafts;
        this.chunkLookup = chunkLookup;
        this.identity = identity;
        this.qa = qa;
        this.clock = clock;
        this.enqueuer = enqueuer;
        this.reputation = reputation;
    }

    private static final ReviewTaskEnqueuer NO_OP_ENQUEUER = new ReviewTaskEnqueuer() {
        @Override
        public void enqueueDraft(long draftId, long courseId, long questionId, long runId, Instant now) {
        }

        @Override
        public void enqueueInsufficientEvidence(long courseId, long questionId, long runId, Instant now) {
        }
    };

    /** 测试桩：允许生成且余额充足，保持旧测试行为不变。 */
    private static final ReputationApi NO_OP_REPUTATION = new ReputationApi() {
        @Override
        public com.campusoverflow.reputation.api.ReputationSummary summary(long userId) {
            return new com.campusoverflow.reputation.api.ReputationSummary(userId, 0);
        }

        @Override
        public java.util.Map<Long, Integer> reputations(java.util.Collection<Long> userIds) {
            return java.util.Map.of();
        }

        @Override
        public boolean consumePoints(long userId, int points, String commandId, String refType, long refId) {
            return true;
        }

        @Override
        public int availablePoints(long userId) {
            return Integer.MAX_VALUE;
        }
    };

    /**
     * 学生发起 AI 生成：校验成员资格与问题，按幂等键查重，落 QUEUED 任务。
     * B15 起取消「已产出/进行中不得再生成」的限制：同一问题可反复生成；每个问题前
     * {@link #FREE_QUOTA} 次免费，之后每次扣 {@link #POINTS_PER_RUN} 积分（跨版本累计，按请求者计）。
     * 扣费与建单同处一个事务：积分不足直接拒绝且不落任务。
     */
    @Transactional
    public AiRunView enqueue(Actor actor, long questionId) {
        QuestionRef question = qa.findQuestion(questionId)
                .orElseThrow(() -> new NotFoundException("AI-4006", "问题不存在"));
        if (question.deleted()) {
            throw new NotFoundException("AI-4006", "问题已删除");
        }
        Long courseId = question.courseId();
        if (courseId == null) {
            throw new BusinessRuleException("AI-4003", "仅课程内问题支持 AI 生成");
        }
        requireMember(actor, courseId);

        // 同一（问题, 版本, 请求者）的序号仅用于生成唯一幂等键，不再作为「能否再生成」的闸门。
        List<AiRun> history = runs.findHistory(questionId, question.version(), actor.userId());
        String baseKey = questionId + ":" + question.version() + ":" + actor.userId();
        String key = history.isEmpty() ? baseKey : baseKey + ":r" + (history.size() + 1);

        // 计费：累计次数（跨版本、按请求者）达到免费额度后扣积分；commandId 绑定幂等键，重复请求不重复扣费。
        long priorAttempts = runs.countByQuestionAndRequester(questionId, actor.userId());
        if (priorAttempts >= FREE_QUOTA) {
            String commandId = "ai-gen:" + key;
            reputation.consumePoints(actor.userId(), POINTS_PER_RUN, commandId, "AI_RUN", questionId);
        }

        AiRun saved = runs.save(AiRun.enqueue(0, questionId, question.version(), courseId,
                actor.userId(), key, clock.instant()));
        return toView(saved);
    }

    /** 查询某问题的生成计费口径与当前用户余额，供前端展示「前 3 次免费 / 之后 5 积分」。 */
    @Transactional(readOnly = true)
    public AiQuotaView quota(Actor actor, long questionId) {
        QuestionRef question = qa.findQuestion(questionId)
                .orElseThrow(() -> new NotFoundException("AI-4006", "问题不存在"));
        Long courseId = question.courseId();
        if (courseId == null) {
            throw new BusinessRuleException("AI-4003", "仅课程内问题支持 AI 生成");
        }
        requireMember(actor, courseId);
        long used = runs.countByQuestionAndRequester(questionId, actor.userId());
        int freeRemaining = (int) Math.max(0, FREE_QUOTA - used);
        int nextCost = used < FREE_QUOTA ? 0 : POINTS_PER_RUN;
        return new AiQuotaView(questionId, used, freeRemaining, nextCost,
                reputation.availablePoints(actor.userId()));
    }

    /** Python 开始执行：QUEUED → RUNNING。 */
    @Transactional
    public void markRunning(long runId) {
        AiRun run = requireRun(runId);
        run.start();
        runs.save(run);
    }

    /**
     * 唯一写入口：Python agent 提交草稿，Java 终审。
     * 终审链：actor 归属 → 任务 RUNNING → 问题版本未变（STALE）→ 证据充分标记 →
     * 证据块与引用块全部归属本课程 → 引用 ⊆ 授权证据集 → 落 PENDING 草稿 + succeed。
     */
    @Transactional
    public void submitDraft(SubmitDraftCommand cmd) {
        AiRun run = requireRun(cmd.runId());
        if (run.requesterId() != cmd.actorId()) {
            throw new ForbiddenException("AI-4010", "提交者不是任务请求者");
        }
        if (run.status() != AiRunStatus.RUNNING) {
            throw new BusinessRuleException("AI-4004", "仅运行中的任务可提交草稿：" + run.status());
        }
        if (!cmd.sufficient()) {
            throw new BusinessRuleException("AI-4009", "证据不足的任务不能提交草稿，应走拒答终态");
        }

        // STALE 判定：问题在推理期间被编辑则草稿作废
        QuestionRef question = qa.findQuestion(run.questionId())
                .orElseThrow(() -> new NotFoundException("AI-4006", "问题不存在"));
        if (question.version() != run.questionVersion()) {
            run.fail();
            runs.save(run);
            throw new BusinessRuleException("AI-4011", "问题版本已变更，草稿作废（STALE）");
        }

        List<Long> citations = cmd.citations() == null ? List.of() : cmd.citations();
        List<Long> evidence = cmd.evidenceChunkIds() == null ? List.of() : cmd.evidenceChunkIds();
        if (citations.isEmpty()) {
            throw new BusinessRuleException("AI-4009", "草稿必须带引用");
        }
        if (evidence.isEmpty()) {
            throw new BusinessRuleException("AI-4009", "缺少授权证据块");
        }
        // 双层引用校验：证据块与引用块都必须归属本任务课程；引用 ⊆ 证据集
        if (!chunkLookup.allUsableBelongToCourse(evidence, run.courseId())
                || !chunkLookup.allUsableBelongToCourse(citations, run.courseId())
                || !evidence.containsAll(citations)) {
            throw new BusinessRuleException("AI-4009", "引用不在授权证据集内");
        }

        String evidenceVersion = "q" + question.version();
        AnswerDraft saved = drafts.save(AnswerDraft.pending(0, run.id(), run.questionId(), cmd.content(),
                toJsonArray(citations), evidenceVersion, clock.instant()));
        run.succeed();
        runs.save(run);
        // B10-2：草稿与审核任务同事务落地，杜绝「有草稿无任务」
        enqueuer.enqueueDraft(saved.id(), run.courseId(), run.questionId(), run.id(), clock.instant());
    }

    /** Python 判定证据不足：结构化拒答终态，不落草稿。 */
    @Transactional
    public void insufficientEvidence(long runId) {
        AiRun run = requireRun(runId);
        run.insufficientEvidence();
        runs.save(run);
        // B10-2：结构化拒答也进教师队列，便于补充资料
        enqueuer.enqueueInsufficientEvidence(run.courseId(), run.questionId(), run.id(), clock.instant());
    }

    /** Python 推理失败：FAILED 终态。 */
    @Transactional
    public void fail(long runId) {
        AiRun run = requireRun(runId);
        run.fail();
        runs.save(run);
    }

    /**
     * MCP 工具统一鉴权入口：校验 run 存在且 actor 是该任务的请求者（E8），返回任务上下文。
     * 与 get 不同：这里严格限定请求者本人，教师/管理员也不代行；防止 agent 越权操作他人任务。
     */
    @Transactional(readOnly = true)
    public AiRunView assertToolAccess(long runId, long actorId) {
        AiRun run = requireRun(runId);
        if (run.requesterId() != actorId) {
            throw new ForbiddenException("AI-4010", "actor 不是该 AI 任务的请求者");
        }
        return toView(run);
    }

    @Transactional(readOnly = true)
    public AiRunView get(Actor actor, long runId) {
        AiRun run = requireRun(runId);
        if (run.requesterId() != actor.userId()
                && !actor.isAdmin()
                && !identity.canManageCourse(actor.userId(), run.courseId())) {
            throw new ForbiddenException("AI-4007", "无权查看该 AI 任务");
        }
        return toView(run);
    }

    private AiRun requireRun(long id) {
        return runs.findById(id)
                .orElseThrow(() -> new NotFoundException("AI-4006", "AI 任务不存在"));
    }

    private void requireMember(Actor actor, long courseId) {
        if (!actor.isAdmin() && !identity.isCourseMember(actor.userId(), courseId)) {
            throw new ForbiddenException("AI-4007", "非课程成员无权发起 AI 生成");
        }
    }

    private static String toJsonArray(List<Long> values) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(values.get(i));
        }
        return sb.append(']').toString();
    }

    private static AiRunView toView(AiRun run) {
        return new AiRunView(run.id(), run.questionId(), run.questionVersion(), run.courseId(),
                run.requesterId(), run.status().name(), run.idempotencyKey(), run.createdAt());
    }
}
