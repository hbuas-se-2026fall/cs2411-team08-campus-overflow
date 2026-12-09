-- B12-1 审计查询：原 audit_log 只有 (actor_id, created_at) 与 (action, created_at) 两个联合索引，
-- 管理后台按时间范围 + 目标对象检索会退化为全表扫描，这里补齐两条覆盖索引。
ALTER TABLE audit_log
    ADD KEY idx_audit_created (created_at),
    ADD KEY idx_audit_target (target_type, target_id, created_at);
