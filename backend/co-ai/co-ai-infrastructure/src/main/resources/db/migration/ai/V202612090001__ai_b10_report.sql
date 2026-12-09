-- B10-3：举报与来源失效复核。
-- 举报去重合并：同 (target_type, target_id, reason_type) 未终结且在时间窗内的举报并入既有任务。
-- 逻辑外键沿用 B06/B08/B09/B10 约定；表名 ai_ 前缀。

CREATE TABLE ai_report (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    course_id     BIGINT       NOT NULL COMMENT '归属课程（逻辑外键 id_course）',
    question_id   BIGINT       NOT NULL COMMENT '目标问题（逻辑外键 qa_question.id；ANSWER 时为答案所属问题）',
    target_type   VARCHAR(16)  NOT NULL COMMENT 'QUESTION / ANSWER',
    target_id     BIGINT       NOT NULL COMMENT '被举报对象 ID',
    reporter_id   BIGINT       NOT NULL COMMENT '举报人（逻辑外键 id_user）',
    reason_type   VARCHAR(32)  NOT NULL COMMENT 'SPAM / INAPPROPRIATE / WRONG / OTHER',
    detail        VARCHAR(2000) NULL    COMMENT '举报说明',
    `status`      VARCHAR(32)  NOT NULL COMMENT 'OPEN / RESOLVED / DISMISSED',
    merged_count  INT          NOT NULL DEFAULT 1 COMMENT '合并进来的举报数（含首次）',
    review_task_id BIGINT      NULL     COMMENT '关联的审核任务（逻辑外键 ai_review_task.id）',
    created_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    resolved_at   DATETIME(6)  NULL,
    PRIMARY KEY (id),
    KEY idx_ai_report_target (target_type, target_id, `status`, id),
    KEY idx_ai_report_course (course_id, `status`, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 审核任务记录来源对象：REPORT → ai_report.id；SOURCE_INVALID → 已发布 qa_answer.id。
ALTER TABLE ai_review_task
    ADD COLUMN source_type VARCHAR(16) NULL COMMENT '来源对象类型：REPORT / ANSWER（SOURCE_INVALID 任务）',
    ADD COLUMN source_id   BIGINT      NULL COMMENT '来源对象 ID',
    ADD KEY idx_ai_review_source (source_type, source_id);
