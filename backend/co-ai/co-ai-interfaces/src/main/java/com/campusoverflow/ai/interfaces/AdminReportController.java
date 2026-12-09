package com.campusoverflow.ai.interfaces;

import com.campusoverflow.ai.application.AdminReportView;
import com.campusoverflow.ai.application.ReportAdminFilter;
import com.campusoverflow.ai.application.ReportAdminService;
import com.campusoverflow.ai.domain.ReportReasonType;
import com.campusoverflow.ai.domain.ReportStatus;
import com.campusoverflow.ai.domain.ReportTargetType;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.Locale;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端举报接口（B12-3）。URL 级授权（hasRole ADMIN）在 SecurityConfig 中配置，
 * 应用层仍会再次校验；这里只做参数解析与转发。
 */
@Tag(name = "管理 Admin · 举报")
@RestController
@RequestMapping("/api/v1/admin/reports")
public class AdminReportController {

    private final ReportAdminService reports;

    public AdminReportController(ReportAdminService reports) {
        this.reports = reports;
    }

    @Operation(summary = "跨课程巡检举报（按状态/类型/原因/课程/时间过滤，新到旧）")
    @GetMapping
    public PageResult<AdminReportView> search(
            @Parameter(hidden = true) Actor actor,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String reasonType,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        ReportAdminFilter filter = new ReportAdminFilter(parse(status, ReportStatus.class, "status"),
                parse(targetType, ReportTargetType.class, "targetType"),
                parse(reasonType, ReportReasonType.class, "reasonType"),
                courseId, from, to);
        return reports.search(actor, filter, new PageRequest(page, size));
    }

    @Operation(summary = "驳回举报（终态 DISMISSED，不动内容）")
    @PostMapping("/{id}/dismiss")
    public AdminReportView dismiss(@Parameter(hidden = true) Actor actor, @PathVariable long id,
                                   @RequestBody(required = false) CloseRequest req) {
        return reports.dismiss(actor, id, req == null ? null : req.comment());
    }

    @Operation(summary = "受理举报（终态 RESOLVED，内容处置交由审核任务）")
    @PostMapping("/{id}/resolve")
    public AdminReportView resolve(@Parameter(hidden = true) Actor actor, @PathVariable long id,
                                   @RequestBody(required = false) CloseRequest req) {
        return reports.resolve(actor, id, req == null ? null : req.comment());
    }

    private static <E extends Enum<E>> E parse(String raw, Class<E> type, String name) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("AI-4021", "非法的筛选参数 " + name + "：" + raw);
        }
    }

    public record CloseRequest(String comment) {
    }
}
