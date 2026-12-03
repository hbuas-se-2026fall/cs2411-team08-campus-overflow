-- B07：相似问题推荐反馈明细（曝光/点击）+ 推荐候选可见范围说明。
-- 曝光天然重复，因此除主键外无唯一约束；供 B09 语义推荐 CTR 评估。
CREATE TABLE dis_rec_event (
    id                 BIGINT      NOT NULL AUTO_INCREMENT,
    question_id        BIGINT      NOT NULL COMMENT '当前问题（推荐发起方）',
    source_question_id BIGINT      NOT NULL COMMENT '被曝光/被点击的候选问题',
    kind               VARCHAR(16) NOT NULL COMMENT 'EXPOSED / CLICKED',
    actor_id           BIGINT      NULL COMMENT '匿名曝光为 NULL',
    created_at         DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_rec_event_pair (question_id, source_question_id, kind),
    KEY idx_rec_event_created (created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
