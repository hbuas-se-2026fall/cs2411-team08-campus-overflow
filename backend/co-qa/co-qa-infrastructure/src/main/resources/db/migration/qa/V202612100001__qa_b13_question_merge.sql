-- B13 重复问题合并（问答侧）：源问题留 merged_into 供跳转，合并留痕一行一源题。
ALTER TABLE qa_question
    ADD COLUMN merged_into BIGINT NULL COMMENT '合并后的目标问题（逻辑引用 qa_question.id）',
    ADD KEY idx_question_merged (merged_into);

CREATE TABLE qa_question_merge (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    source_question_id BIGINT       NOT NULL COMMENT '被合并掉的源问题',
    target_question_id BIGINT       NOT NULL COMMENT '保留的目标问题',
    candidate_id       BIGINT       NULL COMMENT '来源候选（逻辑引用 dis_duplicate_candidate.id）',
    moved_answers      INT          NOT NULL DEFAULT 0,
    moved_comments     INT          NOT NULL DEFAULT 0,
    moved_votes        INT          NOT NULL DEFAULT 0,
    dropped_votes      INT          NOT NULL DEFAULT 0 COMMENT '同人双票丢弃的源票数',
    reason             VARCHAR(500) NOT NULL,
    merged_by          BIGINT       NOT NULL,
    created_at         DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_question_merge_source (source_question_id),
    KEY idx_question_merge_target (target_question_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
