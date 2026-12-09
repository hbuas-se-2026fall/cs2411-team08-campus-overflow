-- B11-1：困惑点跟进记录。(question_id) 唯一，重复标记覆盖；撤销跟进即删除行，不引入 OPEN 状态。
CREATE TABLE dis_gap_followup (
    question_id BIGINT       NOT NULL,
    course_id   BIGINT       NOT NULL,
    status      VARCHAR(16)  NOT NULL COMMENT 'HANDLED / IGNORED',
    note        VARCHAR(200) NULL,
    handled_by  BIGINT       NOT NULL,
    handled_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (question_id),
    KEY idx_gap_followup_course (course_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
