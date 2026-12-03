package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.Guard;
import java.time.Instant;

/**
 * AI 生成任务聚合。Java 是业务主脑：持有任务状态机、权限边界与终审权；
 * Python langgraph 是推理子脑，只能通过唯一写入口提交草稿交 Java 终审（B08 方案 D9/通道纪律）。
 */
public class AiRun {

    private final long id;
    private final long questionId;
    private final long questionVersion;
    private final long courseId;
    private final long requesterId;
    private AiRunStatus status;
    private final String idempotencyKey;
    private final Instant createdAt;

    private AiRun(long id, long questionId, long questionVersion, long courseId, long requesterId,
                  AiRunStatus status, String idempotencyKey, Instant createdAt) {
        this.id = id;
        this.questionId = questionId;
        this.questionVersion = questionVersion;
        this.courseId = courseId;
        this.requesterId = requesterId;
        this.status = status;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = createdAt;
    }

    /** 新建任务：初始 QUEUED，用幂等键防止同一问题版本重复请求。 */
    public static AiRun enqueue(long id, long questionId, long questionVersion, long courseId,
                                long requesterId, String idempotencyKey, Instant now) {
        return new AiRun(id, questionId, questionVersion, courseId, requesterId,
                AiRunStatus.QUEUED,
                Guard.requireText(idempotencyKey, 1, 200, "AI-4003", "幂等键"),
                Guard.requireNonNull(now, "AI-4003", "创建时间"));
    }

    public static AiRun reconstitute(long id, long questionId, long questionVersion, long courseId,
                                     long requesterId, AiRunStatus status, String idempotencyKey, Instant createdAt) {
        return new AiRun(id, questionId, questionVersion, courseId, requesterId, status, idempotencyKey, createdAt);
    }

    public void start() {
        if (!status.canStart()) {
            throw new BusinessRuleException("AI-4004", "仅排队中的任务可开始：" + status);
        }
        this.status = AiRunStatus.RUNNING;
    }

    /** 唯一写入口的成功终态：生成了带引用的答案。 */
    public void succeed() {
        requireRunning();
        this.status = AiRunStatus.SUCCEEDED;
    }

    /** 证据不足的结构化拒答终态。 */
    public void insufficientEvidence() {
        requireRunning();
        this.status = AiRunStatus.INSUFFICIENT_EVIDENCE;
    }

    /** 失败终态。 */
    public void fail() {
        requireRunning();
        this.status = AiRunStatus.FAILED;
    }

    /** 终态前可取消。 */
    public void cancel() {
        if (status.isTerminal()) {
            throw new BusinessRuleException("AI-4004", "终态任务不可取消：" + status);
        }
        this.status = AiRunStatus.CANCELLED;
    }

    private void requireRunning() {
        if (status != AiRunStatus.RUNNING) {
            throw new BusinessRuleException("AI-4004", "仅运行中的任务可推进终态：" + status);
        }
    }

    public long id() { return id; }
    public long questionId() { return questionId; }
    public long questionVersion() { return questionVersion; }
    public long courseId() { return courseId; }
    public long requesterId() { return requesterId; }
    public AiRunStatus status() { return status; }
    public String idempotencyKey() { return idempotencyKey; }
    public Instant createdAt() { return createdAt; }
}
