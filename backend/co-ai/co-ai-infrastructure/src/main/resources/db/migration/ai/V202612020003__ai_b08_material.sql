-- B08：课程资料与知识入库。Java 是业务主脑，持有资料元数据与状态机；
-- Python 解析分块后写 ai_chunk + Qdrant。全部逻辑外键，无物理外键（沿用 B06 约定）。
CREATE TABLE ai_material (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    course_id    BIGINT       NOT NULL COMMENT '归属课程（逻辑外键 id_course）',
    title        VARCHAR(200) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    storage_path VARCHAR(500) NOT NULL COMMENT '受控存储路径（二进制不走 MCP）',
    uploader_id  BIGINT       NOT NULL COMMENT '上传人（逻辑外键 id_user）',
    status       VARCHAR(20)  NOT NULL COMMENT 'UPLOADED/PROCESSING/READY/PUBLISHED/FAILED/DISABLED',
    created_at   DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_ai_material_course (course_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE ai_chunk (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    material_id       BIGINT       NOT NULL COMMENT '所属资料（逻辑外键 ai_material.id）',
    course_id         BIGINT       NOT NULL COMMENT '冗余课程 ID，用于 Qdrant 命名空间隔离',
    chunk_index       INT          NOT NULL COMMENT '块序号',
    content           TEXT         NOT NULL,
    chapter           VARCHAR(200) DEFAULT NULL COMMENT '章节标题（结构感知分块）',
    page_no           INT          DEFAULT NULL COMMENT '页码（可提取文本 PDF）',
    start_offset      INT          DEFAULT NULL COMMENT '正文起始偏移，用于引用定位',
    end_offset        INT          DEFAULT NULL COMMENT '正文结束偏移',
    token_count       INT          NOT NULL DEFAULT 0,
    created_at        DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_chunk_material_index (material_id, chunk_index),
    KEY idx_ai_chunk_course (course_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
