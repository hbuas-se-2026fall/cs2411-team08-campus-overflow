package com.campusoverflow.identity.interfaces;

import com.campusoverflow.identity.application.audit.AuditLogEntry;
import com.campusoverflow.identity.application.audit.AuditLogFilter;
import com.campusoverflow.identity.application.audit.AuditLogQueryService;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理员审计查询接口。URL 级授权（hasRole ADMIN）在 SecurityConfig 中配置，应用层仍会再次校验。 */
@Tag(name = "管理 Admin")
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
public class AuditLogController {

    private final AuditLogQueryService audits;

    public AuditLogController(AuditLogQueryService audits) {
        this.audits = audits;
    }

    @Operation(summary = "按条件分页查询审计日志（新到旧）")
    @GetMapping
    public PageResult<AuditLogEntry> search(
            @Parameter(hidden = true) Actor actor,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Long actorId,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return audits.search(actor, new AuditLogFilter(action, actorId, targetType, targetId, from, to),
                new PageRequest(page, size));
    }

    @Operation(summary = "列出可选的动作类型")
    @GetMapping("/actions")
    public List<String> actions(@Parameter(hidden = true) Actor actor) {
        return audits.actions(actor);
    }
}
