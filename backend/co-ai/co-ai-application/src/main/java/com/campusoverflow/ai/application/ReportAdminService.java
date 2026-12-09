package com.campusoverflow.ai.application;

import com.campusoverflow.ai.domain.Report;
import com.campusoverflow.ai.domain.ReportRepository;
import com.campusoverflow.shared.audit.AuditTrail;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用例：管理端跨课程巡检举报并做归档处置（B12-3）。
 *
 * <p>与教师侧 {@link ReportService} 的分工：教师只看得到自己课程的举报、处置走审核任务；
 * 管理员需要全平台视角，因此这里提供跨课程列表 + 两个「只改举报状态」的终态动作。
 * 真正的隐藏/恢复仍由审核任务与治理事件链路负责，这里不越权改内容。
 */
@Service
public class ReportAdminService {

    /** 单次检索允许的最大时间跨度，与审计查询保持一致。 */
    static final Duration MAX_RANGE = Duration.ofDays(366);

    private final ReportRepository reports;
    private final ReportQueryPort queries;
    private final AuditTrail audit;
    private final Clock clock;

    public ReportAdminService(ReportRepository reports, ReportQueryPort queries, AuditTrail audit, Clock clock) {
        this.reports = reports;
        this.queries = queries;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<AdminReportView> search(Actor actor, ReportAdminFilter filter, PageRequest page) {
        requireAdmin(actor);
        return queries.search(bounded(filter), page);
    }

    /** 驳回举报：仅标记 DISMISSED，不触碰被举报内容。 */
    @Transactional
    public AdminReportView dismiss(Actor actor, long reportId, String comment) {
        requireAdmin(actor);
        return close(actor, reportId, comment, false);
    }

    /** 受理举报：标记 RESOLVED，内容处置由关联审核任务另行完成。 */
    @Transactional
    public AdminReportView resolve(Actor actor, long reportId, String comment) {
        requireAdmin(actor);
        return close(actor, reportId, comment, true);
    }

    private AdminReportView close(Actor actor, long reportId, String comment, boolean accepted) {
        Report report = reports.findById(reportId)
                .orElseThrow(() -> new NotFoundException("AI-4015", "举报不存在"));
        Instant now = clock.instant();
        if (accepted) {
            report.resolve(now);
        } else {
            report.dismiss(now);
        }
        Report saved = reports.save(report);
        audit.record(accepted ? "REPORT_RESOLVED" : "REPORT_DISMISSED", actor.userId(), "REPORT",
                String.valueOf(reportId), note(comment));
        return AdminReportView.of(saved);
    }

    private static ReportAdminFilter bounded(ReportAdminFilter filter) {
        Instant from = filter.from();
        Instant to = filter.to();
        if (from != null && to != null) {
            if (from.isAfter(to)) {
                throw new BusinessRuleException("AI-4022", "查询起始时间不能晚于结束时间");
            }
            if (Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
                throw new BusinessRuleException("AI-4023", "单次查询的时间跨度不得超过 366 天");
            }
        }
        return filter;
    }

    private static String note(String comment) {
        return comment == null || comment.isBlank() ? null : comment.trim();
    }

    private static void requireAdmin(Actor actor) {
        if (!actor.isAdmin()) {
            throw new ForbiddenException("AI-4014", "仅管理员可巡检全平台举报");
        }
    }
}
