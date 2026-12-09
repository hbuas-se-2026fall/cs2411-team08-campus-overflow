package com.campusoverflow.identity.application.audit;

import com.campusoverflow.identity.application.port.AuditLogQueryPort;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用例：管理员查询审计日志（只读）。
 *
 * <p>审计数据只追加、不修改，因此这里没有任何写路径：写入统一走 shared 的 {@code AuditTrail}。
 * 权限做两层校验（URL 层 {@code /api/v1/admin/**} 与应用层各一次），参数上限用于避免
 * 一次请求把整表拉成响应体。
 */
@Service
@Transactional(readOnly = true)
public class AuditLogQueryService {

    /** 单次查询允许的最大时间跨度：覆盖一学年足够，又能保证命中 created_at 索引。 */
    static final Duration MAX_RANGE = Duration.ofDays(366);

    private final AuditLogQueryPort logs;

    public AuditLogQueryService(AuditLogQueryPort logs) {
        this.logs = logs;
    }

    public PageResult<AuditLogEntry> search(Actor actor, AuditLogFilter filter, PageRequest page) {
        requireAdmin(actor);
        return logs.search(normalize(filter), page);
    }

    public List<String> actions(Actor actor) {
        requireAdmin(actor);
        return logs.distinctActions();
    }

    /** 空白条件按「不限」处理；时间区间做方向与跨度校验。 */
    private static AuditLogFilter normalize(AuditLogFilter filter) {
        Instant from = filter.from();
        Instant to = filter.to();
        if (from != null && to != null) {
            if (from.isAfter(to)) {
                throw new BusinessRuleException("ID-1016", "查询起始时间不能晚于结束时间");
            }
            if (Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
                throw new BusinessRuleException("ID-1017", "单次查询的时间跨度不得超过 366 天");
            }
        }
        return new AuditLogFilter(text(filter.action()), filter.actorId(), text(filter.targetType()),
                text(filter.targetId()), from, to);
    }

    private static String text(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }

    private static void requireAdmin(Actor actor) {
        if (!actor.isAdmin()) {
            throw new ForbiddenException("ID-3001", "仅管理员可执行该操作");
        }
    }
}
