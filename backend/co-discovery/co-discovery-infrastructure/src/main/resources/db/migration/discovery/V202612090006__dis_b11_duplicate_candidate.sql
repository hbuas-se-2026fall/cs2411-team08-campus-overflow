-- B11-3：重复问题候选。同一课程内 (源问题, 目标问题) 唯一，源 ID 恒小于目标 ID。
-- 本轮只做「发现 + 忽略」；真正的合并涉及转移回答/投票/采纳，属 qa 聚合职责，单独立批。
CREATE TABLE dis_duplicate_candidate (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    course_id          BIGINT       NOT NULL,
    source_question_id BIGINT       NOT NULL COMMENT 'ID 较小者，保证同一对问题只有一条记录',
    target_question_id BIGINT       NOT NULL,
    similarity         DECIMAL(5,4) NOT NULL COMMENT '标题字二元 Jaccard 相似度',
    shared_tags        VARCHAR(400) NULL COMMENT '共享标签，逗号分隔（判定辅助证据）',
    status             VARCHAR(16)  NOT NULL COMMENT 'PENDING / DISMISSED',
    detected_at        DATETIME(6)  NOT NULL,
    handled_by         BIGINT       NULL,
    handled_at         DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_dup_candidate (course_id, source_question_id, target_question_id),
    KEY idx_dup_candidate_status (course_id, status, similarity)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
