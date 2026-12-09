-- B10-2：教师审核队列与草稿发布。
-- 三张表全部使用逻辑外键，沿用 B06/B08/B09 约定；表名 ai_ 前缀。
-- version 由领域状态机自行递增（非 JPA @Version），配合 expectedVersion 做乐观锁。

CREATE TABLE ai_review_task (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    course_id    BIGINT       NOT NULL COMMENT '归属课程（逻辑外键 id_course）',
    question_id  BIGINT       NOT NULL COMMENT '目标问题（逻辑外键 qa_question.id）',
    draft_id     BIGINT       NULL     COMMENT 'AI 草稿（逻辑外键 ai_answer_draft.id；拒答/反馈任务为空）',
    run_id       BIGINT       NULL     COMMENT 'AI 任务（逻辑外键 ai_run.id）',
    reason       VARCHAR(32)  NOT NULL COMMENT 'AI_DRAFT/INSUFFICIENT_EVIDENCE/AI_FEEDBACK/SOURCE_INVALID/REPORT',
    priority     INT          NOT NULL DEFAULT 0 COMMENT '数值越大越优先',
    status       VARCHAR(32)  NOT NULL COMMENT 'OPEN/IN_PROGRESS/WAITING_INFO/RESOLVED/DISMISSED',
    assignee_id  BIGINT       NULL     COMMENT '领取人（逻辑外键 id_user）',
    `version`    BIGINT       NOT NULL DEFAULT 0 COMMENT '领域乐观锁版本，每次状态变更 +1',
    `comment`    VARCHAR(2000) NULL    COMMENT '最近一次处理意见',
    created_at   DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at   DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    resolved_at  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_review_draft (draft_id),
    KEY idx_ai_review_queue (course_id, status, priority, id),
    KEY idx_ai_review_run (run_id, reason, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE ai_review_action (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    task_id          BIGINT       NOT NULL COMMENT '审核任务（逻辑外键 ai_review_task.id）',
    actor_id         BIGINT       NOT NULL COMMENT '操作者（逻辑外键 id_user）',
    action           VARCHAR(32)  NOT NULL COMMENT 'CLAIM/APPROVE/EDIT_AND_APPROVE/REJECT/FEEDBACK',
    `comment`        VARCHAR(2000) NULL,
    expected_version BIGINT       NOT NULL COMMENT '操作时的乐观锁快照',
    created_at       DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_ai_review_action_task (task_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE ai_draft_revision (
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    draft_id            BIGINT      NOT NULL COMMENT 'AI 草稿（逻辑外键 ai_answer_draft.id）',
    reviewer_id         BIGINT      NOT NULL COMMENT '审核教师（逻辑外键 id_user，同时也是正式回答作者）',
    original_content    MEDIUMTEXT  NOT NULL COMMENT '草稿原文',
    revised_content     MEDIUMTEXT  NOT NULL COMMENT '审核后正文（未修订则与原文相同）',
    published_answer_id BIGINT      NULL     COMMENT '发布出的 qa_answer.id',
    created_at          DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_ai_draft_revision_draft (draft_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
