-- B10-4：内容治理隐藏状态。与软删除分离，支持 RESTORE 恢复可见性。

ALTER TABLE qa_question
    ADD COLUMN moderation_hidden TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否被治理隐藏',
    ADD COLUMN moderation_hidden_at DATETIME(6) NULL COMMENT '治理隐藏时间',
    ADD COLUMN moderation_hidden_by BIGINT NULL COMMENT '治理操作者',
    ADD COLUMN moderation_reason VARCHAR(64) NULL COMMENT '治理原因';

ALTER TABLE qa_answer
    ADD COLUMN moderation_hidden TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否被治理隐藏',
    ADD COLUMN moderation_hidden_at DATETIME(6) NULL COMMENT '治理隐藏时间',
    ADD COLUMN moderation_hidden_by BIGINT NULL COMMENT '治理操作者',
    ADD COLUMN moderation_reason VARCHAR(64) NULL COMMENT '治理原因';
