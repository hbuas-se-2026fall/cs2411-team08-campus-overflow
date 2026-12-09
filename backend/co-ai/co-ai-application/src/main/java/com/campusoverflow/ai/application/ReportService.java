package com.campusoverflow.ai.application;

import com.campusoverflow.ai.domain.Report;
import com.campusoverflow.ai.domain.ReportReasonType;
import com.campusoverflow.ai.domain.ReportRepository;
import com.campusoverflow.ai.domain.ReportStatus;
import com.campusoverflow.ai.domain.ReportTargetType;
import com.campusoverflow.ai.domain.ReviewTask;
import com.campusoverflow.ai.domain.ReviewTaskReason;
import com.campusoverflow.ai.domain.ReviewTaskRepository;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.qa.api.QaQueryApi;
import com.campusoverflow.qa.api.QuestionRef;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 举报用例（B10-3）。学生提交举报 → 校验目标 → 同 (目标,原因) 时间窗内去重合并 →
 * 命中则并入既有举报并计数，否则新建举报 + 同事务登记 REPORT 审核任务。
 * 举报只分类与合并，不按次数判定内容错误；最终处置由教师审核任务决定。
 */
@Service
public class ReportService {

    /** 去重合并时间窗（小时）：同目标同原因在此窗口内的未终结举报视为重复。 */
    static final int MERGE_WINDOW_HOURS = 24;

    private final ReportRepository reports;
    private final ReviewTaskRepository tasks;
    private final QaQueryApi qa;
    private final IdentityApi identity;
    private final Clock clock;

    public ReportService(ReportRepository reports, ReviewTaskRepository tasks, QaQueryApi qa,
                         IdentityApi identity, Clock clock) {
        this.reports = reports;
        this.tasks = tasks;
        this.qa = qa;
        this.identity = identity;
        this.clock = clock;
    }

    /** 学生提交举报。返回 merged=false 表示新建，true 表示并入既有举报。 */
    @Transactional
    public ReportView submit(Actor actor, SubmitReportCommand cmd) {
        ReportTargetType targetType = ReportTargetType.parse(cmd.targetType());
        ReportReasonType reasonType = ReportReasonType.parse(cmd.reasonType());
        if (cmd.targetId() <= 0) {
            throw new BusinessRuleException("AI-4019", "举报目标 ID 非法");
        }
        // 目标可见性校验：QUESTION 严格查问题；ANSWER 宽松校验其所属问题存在且未删。
        long courseId = validateTarget(targetType, cmd.targetId(), cmd.questionId());
        Instant now = clock.instant();
        Instant since = now.minus(MERGE_WINDOW_HOURS, ChronoUnit.HOURS);

        Optional<Report> existing = reports.findMergeable(targetType, cmd.targetId(), reasonType, since);
        if (existing.isPresent()) {
            Report merged = existing.get();
            merged.merge(cmd.detail());
            Report saved = reports.save(merged);
            return toView(saved, true);
        }

        Report report = reports.save(Report.open(0, courseId, cmd.questionId(), targetType,
                cmd.targetId(), actor.userId(), reasonType, cmd.detail(), now));
        // 举报与审核任务同事务落地；来源对象指向 ai_report.id，供教师详情与去重追溯。
        ReviewTask task = tasks.save(ReviewTask.open(0, courseId, cmd.questionId(), null, null,
                ReviewTaskReason.REPORT, "REPORT", report.id(), now));
        report.bindReviewTask(task.id());
        Report saved = reports.save(report);
        return toView(saved, false);
    }

    @Transactional(readOnly = true)
    public PageResult<ReportView> listByCourse(Actor actor, long courseId, ReportFilter filter, PageRequest page) {
        requireReviewer(actor, courseId);
        ReportStatus status = filter == null ? null : filter.status();
        return reports.findByCourse(courseId, status, page).map(r -> toView(r, false));
    }

    @Transactional(readOnly = true)
    public ReportView detail(Actor actor, long reportId) {
        Report report = reports.findById(reportId)
                .orElseThrow(() -> new NotFoundException("AI-4015", "举报不存在"));
        requireReviewer(actor, report.courseId());
        return toView(report, false);
    }

    /** 目标存在性/可见性校验，返回目标所属课程 ID。 */
    private long validateTarget(ReportTargetType targetType, long targetId, long questionId) {
        QuestionRef question = qa.findQuestion(questionId)
                .orElseThrow(() -> new NotFoundException("AI-4019", "目标问题不存在"));
        if (question.deleted()) {
            throw new BusinessRuleException("AI-4019", "目标问题已删除，不能举报");
        }
        if (question.courseId() == null) {
            throw new BusinessRuleException("AI-4019", "仅课程内内容支持举报");
        }
        if (targetType == ReportTargetType.QUESTION) {
            if (targetId != questionId) {
                throw new BusinessRuleException("AI-4019", "问题举报的 targetId 必须与 questionId 一致");
            }
        } else {
            // 宽松校验：QaQueryApi 无 findAnswer，最终有效性交教师审核判断（见方案 D4）。
            if (targetId <= 0) {
                throw new BusinessRuleException("AI-4019", "被举报回答 ID 非法");
            }
        }
        return question.courseId();
    }

    private void requireReviewer(Actor actor, long courseId) {
        if (!actor.isAdmin() && !identity.canManageCourse(actor.userId(), courseId)) {
            throw new com.campusoverflow.shared.domain.ForbiddenException("AI-4014", "非课程审核者，无权查看举报");
        }
    }

    private static ReportView toView(Report r, boolean merged) {
        return new ReportView(r.id(), r.courseId(), r.questionId(), r.targetType().name(), r.targetId(),
                r.reporterId(), r.reasonType().name(), r.detail(), r.status().name(), r.mergedCount(),
                r.reviewTaskId(), merged, r.createdAt());
    }
}
