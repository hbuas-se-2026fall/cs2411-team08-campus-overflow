package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.Guard;
import java.time.Instant;

/**
 * 举报聚合根（B10-3）。领域层纯 Java，不感知 Spring / JPA。
 * 举报只分类与合并，不按次数判定内容错误（计划 B10）；最终处置由教师审核任务决定。
 */
public class Report {

    private final long id;
    private final long courseId;
    private final long questionId;
    private final ReportTargetType targetType;
    private final long targetId;
    private final long reporterId;
    private final ReportReasonType reasonType;
    private String detail;
    private ReportStatus status;
    private int mergedCount;
    private Long reviewTaskId;
    private final Instant createdAt;
    private Instant resolvedAt;

    private Report(long id, long courseId, long questionId, ReportTargetType targetType, long targetId,
                   long reporterId, ReportReasonType reasonType, String detail, ReportStatus status,
                   int mergedCount, Long reviewTaskId, Instant createdAt, Instant resolvedAt) {
        this.id = id;
        this.courseId = courseId;
        this.questionId = questionId;
        this.targetType = targetType;
        this.targetId = targetId;
        this.reporterId = reporterId;
        this.reasonType = reasonType;
        this.detail = detail;
        this.status = status;
        this.mergedCount = mergedCount;
        this.reviewTaskId = reviewTaskId;
        this.createdAt = createdAt;
        this.resolvedAt = resolvedAt;
    }

    /** 新建举报：初始 OPEN、合并计数为 1。 */
    public static Report open(long id, long courseId, long questionId, ReportTargetType targetType,
                              long targetId, long reporterId, ReportReasonType reasonType,
                              String detail, Instant now) {
        Guard.requireNonNull(targetType, "AI-4018", "举报目标类型");
        Guard.requireNonNull(reasonType, "AI-4018", "举报原因");
        Guard.requireNonNull(now, "AI-4018", "创建时间");
        if (targetId <= 0 || questionId <= 0 || courseId <= 0) {
            throw new BusinessRuleException("AI-4019", "举报目标 ID 非法");
        }
        return new Report(id, courseId, questionId, targetType, targetId, reporterId, reasonType,
                normalizeDetail(detail), ReportStatus.OPEN, 1, null, now, null);
    }

    public static Report reconstitute(long id, long courseId, long questionId, ReportTargetType targetType,
                                      long targetId, long reporterId, ReportReasonType reasonType,
                                      String detail, ReportStatus status, int mergedCount, Long reviewTaskId,
                                      Instant createdAt, Instant resolvedAt) {
        return new Report(id, courseId, questionId, targetType, targetId, reporterId, reasonType,
                detail, status, mergedCount, reviewTaskId, createdAt, resolvedAt);
    }

    /** 合并一条重复举报：计数 +1，刷新说明（若新说明非空）并追加进审核动作的留痕由应用层负责。 */
    public void merge(String newDetail) {
        requireOpen();
        this.mergedCount++;
        if (newDetail != null && !newDetail.isBlank()) {
            this.detail = normalizeDetail(newDetail);
        }
    }

    public void bindReviewTask(long taskId) {
        this.reviewTaskId = taskId;
    }

    public void resolve(Instant now) {
        requireOpen();
        this.status = ReportStatus.RESOLVED;
        this.resolvedAt = Guard.requireNonNull(now, "AI-4015", "处理时间");
    }

    public void dismiss(Instant now) {
        requireOpen();
        this.status = ReportStatus.DISMISSED;
        this.resolvedAt = Guard.requireNonNull(now, "AI-4015", "处理时间");
    }

    private void requireOpen() {
        if (status != ReportStatus.OPEN) {
            throw new BusinessRuleException("AI-4015", "举报已处理，不能重复操作");
        }
    }

    private static String normalizeDetail(String detail) {
        if (detail == null || detail.isBlank()) {
            return null;
        }
        return Guard.requireText(detail, 1, 2000, "AI-4018", "举报说明");
    }

    public long id() { return id; }
    public long courseId() { return courseId; }
    public long questionId() { return questionId; }
    public ReportTargetType targetType() { return targetType; }
    public long targetId() { return targetId; }
    public long reporterId() { return reporterId; }
    public ReportReasonType reasonType() { return reasonType; }
    public String detail() { return detail; }
    public ReportStatus status() { return status; }
    public int mergedCount() { return mergedCount; }
    public Long reviewTaskId() { return reviewTaskId; }
    public Instant createdAt() { return createdAt; }
    public Instant resolvedAt() { return resolvedAt; }
}
