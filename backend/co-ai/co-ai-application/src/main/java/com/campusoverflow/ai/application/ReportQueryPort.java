package com.campusoverflow.ai.application;

import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;

/**
 * 管理端举报读端（B12-3）：跨课程检索，只读。
 * 与域仓储分开，避免把「任意条件的列表查询」塞进聚合的持久化端口（ISP）。
 */
public interface ReportQueryPort {

    PageResult<AdminReportView> search(ReportAdminFilter filter, PageRequest page);
}
