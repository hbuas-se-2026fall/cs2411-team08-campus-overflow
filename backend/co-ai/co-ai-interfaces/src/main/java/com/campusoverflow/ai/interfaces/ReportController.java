package com.campusoverflow.ai.interfaces;

import com.campusoverflow.ai.application.ReportFilter;
import com.campusoverflow.ai.application.ReportService;
import com.campusoverflow.ai.application.ReportView;
import com.campusoverflow.ai.application.SubmitReportCommand;
import com.campusoverflow.ai.domain.ReportStatus;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Locale;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 举报 REST 端点（B10-3）。学生可提交，教师/管理员按课程查询处理。 */
@Tag(name = "AI 举报 Reports")
@RestController
public class ReportController {

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @Operation(summary = "提交举报（同目标+原因 24h 内重复则合并）")
    @PostMapping("/api/v1/reports")
    public ReportView submit(@Parameter(hidden = true) Actor actor,
                             @RequestBody SubmitReportCommand cmd) {
        return reports.submit(actor, cmd);
    }

    @Operation(summary = "教师按课程查举报（按状态过滤，分页）")
    @GetMapping("/api/v1/courses/{courseId}/reports")
    public PageResult<ReportView> list(@Parameter(hidden = true) Actor actor,
                                       @PathVariable long courseId,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        ReportStatus parsed = null;
        if (status != null && !status.isBlank()) {
            try {
                parsed = ReportStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new BusinessRuleException("AI-4015", "非法的举报状态：" + status);
            }
        }
        return reports.listByCourse(actor, courseId, new ReportFilter(parsed), new PageRequest(page, size));
    }

    @Operation(summary = "举报详情")
    @GetMapping("/api/v1/reports/{id}")
    public ReportView detail(@Parameter(hidden = true) Actor actor, @PathVariable long id) {
        return reports.detail(actor, id);
    }
}
