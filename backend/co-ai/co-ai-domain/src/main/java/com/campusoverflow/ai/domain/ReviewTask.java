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
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant resolvedAt;

    private ReviewTask(long id, long courseId, long questionId, Long draftId, Long runId,
                       ReviewTaskReason reason, int priority, ReviewTaskStatus status, Long assigneeId,
                       long version, String comment, Instant createdAt, Instant updatedAt, Instant resolvedAt) {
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
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.resolvedAt = resolvedAt;
    }

    /** 新建待审核任务。draftId / runId 可空（拒答与学生反馈没有草稿）。 */
    public static ReviewTask open(long id, long courseId, long questionId, Long draftId, Long runId,
                                  ReviewTaskReason reason, Instant now) {
        Guard.requireNonNull(reason, "AI-4012", "审核原因");
        Guard.requireNonNull(now, "AI-4012", "创建时间");
        return new ReviewTask(id, courseId, questionId, draftId, runId, reason, reason.defaultPriority(),
                ReviewTaskStatus.OPEN, null, 0L, null, now, now, null);
    }

    public static ReviewTask reconstitute(long id, long courseId, long questionId, Long draftId, Long runId,
                                          ReviewTaskReason reason, int priority, ReviewTaskStatus status,
                                          Long assigneeId, long version, String comment,
                                          Instant createdAt, Instant updatedAt, Instant resolvedAt) {
        return new ReviewTask(id, courseId, questionId, draftId, runId, reason, priority, status, assigneeId,
                version, comment, createdAt, updatedAt, resolvedAt);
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
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
    public Instant resolvedAt() { return resolvedAt; }
}
