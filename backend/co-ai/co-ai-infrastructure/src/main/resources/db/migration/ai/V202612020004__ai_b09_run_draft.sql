-- B09：AI 任务与答案草稿。Java 是业务主脑，持有任务状态机与终审权；
-- Python 推理子脑只能通过唯一写入口提交草稿，终审通过后落 PENDING 草稿（不进 qa_answer、不发奖励）。
-- 全部逻辑外键，无物理外键（沿用 B06/B08 约定）。
CREATE TABLE ai_run (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    question_id       BIGINT       NOT NULL COMMENT '目标问题（逻辑外键 qa_question.id）',
    question_version  BIGINT       NOT NULL COMMENT '发起时的问题版本，用于 STALE 判定',
    course_id         BIGINT       NOT NULL COMMENT '归属课程（逻辑外键 id_course）',
    requester_id      BIGINT       NOT NULL COMMENT '发起人（逻辑外键 id_user）',
    status            VARCHAR(20)  NOT NULL COMMENT 'QUEUED/RUNNING/SUCCEEDED/INSUFFICIENT_EVIDENCE/FAILED/CANCELLED',
    idempotency_key   VARCHAR(200) NOT NULL COMMENT '幂等键 questionId:version:requesterId',
    created_at        DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_run_idempotency (idempotency_key),
    KEY idx_ai_run_course (course_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE ai_answer_draft (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    run_id           BIGINT       NOT NULL COMMENT '来源任务（逻辑外键 ai_run.id）',
    question_id      BIGINT       NOT NULL COMMENT '目标问题（逻辑外键 qa_question.id）',
    content          TEXT         NOT NULL COMMENT '带引用标记的 Markdown 正文',
    citations_json   VARCHAR(8000) NOT NULL COMMENT '引用块 ID 列表 JSON（终审已校验 ⊆ 授权证据集）',
    evidence_version VARCHAR(100) NOT NULL COMMENT '证据版本标记（问题版本等），供 B10 复核',
    status           VARCHAR(20)  NOT NULL COMMENT 'PENDING/APPROVED/REJECTED（B10 审核推进）',
    created_at       DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_draft_run (run_id),
    KEY idx_ai_draft_question (question_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
