-- B10-1：资料版本与来源失效闭环。
-- 旧数据默认视为版本 1、未失效、来源哈希未知。
ALTER TABLE ai_material
    ADD COLUMN version_no  INT          NOT NULL DEFAULT 1 COMMENT '同课程同标题内的版本号',
    ADD COLUMN source_hash VARCHAR(64)  NULL     COMMENT '来源内容摘要（内容哈希，可空）',
    ADD COLUMN replaces_id BIGINT       NOT NULL DEFAULT 0 COMMENT '派生自哪个资料版本（0 表示首版）',
    ADD COLUMN valid_from  DATETIME(6)  NULL     COMMENT '当前版本生效时间',
    ADD COLUMN valid_to    DATETIME(6)  NULL     COMMENT '失效时间；非空即不再作为新回答证据';

ALTER TABLE ai_chunk
    ADD COLUMN material_version INT         NOT NULL DEFAULT 1 COMMENT '所属资料版本号',
    ADD COLUMN source_hash      VARCHAR(64) NULL     COMMENT '来源内容摘要',
    ADD COLUMN valid_to         DATETIME(6) NULL     COMMENT '块失效时间；非空即不可引用';

CREATE INDEX idx_ai_material_valid_to ON ai_material (valid_to);
CREATE INDEX idx_ai_chunk_valid_to ON ai_chunk (valid_to);
CREATE INDEX idx_ai_material_replaces ON ai_material (replaces_id);
