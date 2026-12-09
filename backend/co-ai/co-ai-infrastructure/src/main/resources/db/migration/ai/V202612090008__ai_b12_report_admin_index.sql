-- B12-3 管理端举报巡检：跨课程按状态 + 时间检索。
-- 原索引 (course_id, status, id) 与 (target_type, target_id, status, id) 都以具体对象为前缀，
-- 全平台视角下「不分课程、按状态/时间翻页」无法命中，补一条状态 + 时间索引。
ALTER TABLE ai_report
    ADD KEY idx_ai_report_status_created (`status`, created_at);
