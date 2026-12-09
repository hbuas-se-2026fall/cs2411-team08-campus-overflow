package com.campusoverflow.identity.application.port;

import com.campusoverflow.identity.application.audit.AuditLogEntry;
import com.campusoverflow.identity.application.audit.AuditLogFilter;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import java.util.List;

/**
 * 审计日志读端。audit_log 是平台级只追加表，写入方是 shared 的 AuditTrail；
 * 本端口只暴露查询，实现放在基础设施层，方便用假件做单元测试。
 */
public interface AuditLogQueryPort {

    PageResult<AuditLogEntry> search(AuditLogFilter filter, PageRequest page);

    /** 现存的动作类型，供筛选下拉使用（按字典序）。 */
    List<String> distinctActions();
}
