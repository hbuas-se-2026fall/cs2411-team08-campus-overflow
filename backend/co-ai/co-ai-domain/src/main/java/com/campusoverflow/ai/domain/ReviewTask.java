package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ConflictException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.domain.Guard;
import java.time.Instant;

/**
 * 教师审核任务聚合根（B10-2）。
 * 每次状态变更都递增 version：调用方必须带 expectedVersion，重复 claim / 重复审核
 * 会撞上 AI-4017，从而保证「发布答案 + 草稿 + 任务 + 通知」只发生一次。
 * 领域层保持纯 Java，不感知 Spring / JPA。
 */
public class ReviewTask {

    private final long id;
    private final long courseId;
    private final long questionId;
    private final Long draftId;
    private final Long runId;
    private final ReviewTaskReason reason;
    private final int priority;
    private ReviewTaskStatus status;
    private Long assigneeId;
    private long version;
    private String comment;
    /** 来源对象类型（B10-3）：REPORT / ANSWER；普通 AI 草稿任务为空。 */
    private final String sourceType;
    /** 来源对象 ID（B10-3）：REPORT→ai_report.id，ANSWER→已发布 qa_answer.id。 */
    private final Long sourceId;
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant resolvedAt;

    private ReviewTask(long id, long courseId, long questionId, Long draftId, Long runId,
                       ReviewTaskReason reason, int priority, ReviewTaskStatus status, Long assigneeId,
                       long version, String comment, String sourceType, Long sourceId,
                       Instant createdAt, Instant updatedAt, Instant resolvedAt) {
        this.id = id;
        this.courseId = courseId;
        this.questionId = questionId;
        this.draftId = draftId;
        this.runId = runId;
        this.reason = reason;
        this.priority = priority;
        this.status = status;
        this.assigneeId = assigneeId;
        this.version = version;
        this.comment = comment;
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.resolvedAt = resolvedAt;
    }

    /** 新建待审核任务。draftId / runId 可空（拒答与学生反馈没有草稿）。兼容旧调用：无来源对象。 */
    public static ReviewTask open(long id, long courseId, long questionId, Long draftId, Long runId,
                                  ReviewTaskReason reason, Instant now) {
        return open(id, courseId, questionId, draftId, runId, reason, null, null, now);
    }

    /** B10-3：新建带来源对象的任务（举报 REPORT→ai_report.id，来源失效 ANSWER→已发布回答 id）。 */
    public static ReviewTask open(long id, long courseId, long questionId, Long draftId, Long runId,
                                  ReviewTaskReason reason, String sourceType, Long sourceId, Instant now) {
        Guard.requireNonNull(reason, "AI-4012", "审核原因");
        Guard.requireNonNull(now, "AI-4012", "创建时间");
        return new ReviewTask(id, courseId, questionId, draftId, runId, reason, reason.defaultPriority(),
                ReviewTaskStatus.OPEN, null, 0L, null, sourceType, sourceId, now, now, null);
    }

    public static ReviewTask reconstitute(long id, long courseId, long questionId, Long draftId, Long runId,
                                          ReviewTaskReason reason, int priority, ReviewTaskStatus status,
                                          Long assigneeId, long version, String comment,
                                          Instant createdAt, Instant updatedAt, Instant resolvedAt) {
        return reconstitute(id, courseId, questionId, draftId, runId, reason, priority, status, assigneeId,
                version, comment, null, null, createdAt, updatedAt, resolvedAt);
    }

    /** B10-3：持久化重建（完整字段，含来源对象）。 */
    public static ReviewTask reconstitute(long id, long courseId, long questionId, Long draftId, Long runId,
                                          ReviewTaskReason reason, int priority, ReviewTaskStatus status,
                                          Long assigneeId, long version, String comment, String sourceType,
                                          Long sourceId, Instant createdAt, Instant updatedAt, Instant resolvedAt) {
        return new ReviewTask(id, courseId, questionId, draftId, runId, reason, priority, status, assigneeId,
                version, comment, sourceType, sourceId, createdAt, updatedAt, resolvedAt);
    }

    /** 领取：OPEN → IN_PROGRESS，绑定处理人。 */
    public void claim(long actorId, long expectedVersion, Instant now) {
        assertVersion(expectedVersion);
        requireStatus(ReviewTaskStatus.OPEN, "领取");
        this.assigneeId = actorId;
        this.status = ReviewTaskStatus.IN_PROGRESS;
        bump(now);
    }

    /** 审核通过：IN_PROGRESS → RESOLVED。发布答案由应用服务在同一事务内完成。 */
    public void approve(long actorId, long expectedVersion, Instant now) {
        assertVersion(expectedVersion);
        requireStatus(ReviewTaskStatus.IN_PROGRESS, "通过");
        requireAssignee(actorId);
        this.status = ReviewTaskStatus.RESOLVED;
        this.resolvedAt = now;
        bump(now);
    }

    /** 审核驳回：终态按 reason 定（草稿任务 RESOLVED，其余 DISMISSED）。 */
    public void reject(long actorId, long expectedVersion, String reasonText, Instant now) {
        assertVersion(expectedVersion);
        requireStatus(ReviewTaskStatus.IN_PROGRESS, "驳回");
        requireAssignee(actorId);
        this.comment = reasonText == null || reasonText.isBlank()
                ? null : Guard.requireText(reasonText, 1, 2000, "AI-4012", "处理意见");
        this.status = reason.rejectedStatus();
        this.resolvedAt = now;
        bump(now);
    }

    /** B10-3 请求补充：IN_PROGRESS → WAITING_INFO，必须由任务领取人操作，记录处理意见。 */
    public void requestInfo(long actorId, long expectedVersion, String note, Instant now) {
        assertVersion(expectedVersion);
        requireStatus(ReviewTaskStatus.IN_PROGRESS, "请求补充");
        requireAssignee(actorId);
        this.comment = note == null || note.isBlank()
                ? null : Guard.requireText(note, 1, 2000, "AI-4012", "补充要求");
        this.status = ReviewTaskStatus.WAITING_INFO;
        bump(now);
    }

    /** B10-3 重新处理：WAITING_INFO → IN_PROGRESS（补充到位后继续）。 */
    public void reopen(long actorId, long expectedVersion, Instant now) {
        assertVersion(expectedVersion);
        requireStatus(ReviewTaskStatus.WAITING_INFO, "重新处理");
        if (assigneeId != null && assigneeId != actorId) {
            throw new ForbiddenException("AI-4014", "只有任务领取人可以重新处理");
        }
        this.status = ReviewTaskStatus.IN_PROGRESS;
        bump(now);
    }

    /** B10-3 治理处置：IN_PROGRESS → 指定终态，记录理由。用于 REPORT/SOURCE_INVALID 的维持/隐藏/恢复。 */
    public void resolve(long actorId, long expectedVersion, ReviewTaskStatus terminal, String note, Instant now) {
        assertVersion(expectedVersion);
        requireStatus(ReviewTaskStatus.IN_PROGRESS, "处置");
        requireAssignee(actorId);
        if (!terminal.isTerminal()) {
            throw new BusinessRuleException("AI-4012", "处置目标必须是终态");
        }
        this.comment = note == null || note.isBlank()
                ? null : Guard.requireText(note, 1, 2000, "AI-4012", "处理意见");
        this.status = terminal;
        this.resolvedAt = now;
        bump(now);
    }

    private void bump(Instant now) {
        this.version++;
        this.updatedAt = now;
    }

    private void assertVersion(long expectedVersion) {
        if (version != expectedVersion) {
            throw new ConflictException("AI-4017", "审核任务已被处理或版本已变化，请刷新后重试");
        }
    }

    private void requireAssignee(long actorId) {
        if (assigneeId == null || assigneeId != actorId) {
            throw new ForbiddenException("AI-4014", "只有任务领取人可以处理该审核");
        }
    }

    private void requireStatus(ReviewTaskStatus expected, String operation) {
        if (status != expected) {
            throw new BusinessRuleException("AI-4012", "当前状态不允许" + operation + "：" + status);
        }
    }

    public long id() { return id; }
    public long courseId() { return courseId; }
    public long questionId() { return questionId; }
    public Long draftId() { return draftId; }
    public Long runId() { return runId; }
    public ReviewTaskReason reason() { return reason; }
    public int priority() { return priority; }
    public ReviewTaskStatus status() { return status; }
    public Long assigneeId() { return assigneeId; }
    public long version() { return version; }
    public String comment() { return comment; }
    public String sourceType() { return sourceType; }
    public Long sourceId() { return sourceId; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
    public Instant resolvedAt() { return resolvedAt; }
}
