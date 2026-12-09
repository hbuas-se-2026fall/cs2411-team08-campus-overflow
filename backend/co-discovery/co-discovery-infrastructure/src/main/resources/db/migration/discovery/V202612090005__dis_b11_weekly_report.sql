-- B11-2：课程教学周报快照。按「课程 + 周」唯一，首次生成即固化，重复请求读快照不覆盖，
-- 保证历史周报不随后续判定规则调整而漂移（教学记录需可追溯）。
CREATE TABLE dis_weekly_report (
    id                   BIGINT      NOT NULL AUTO_INCREMENT,
    course_id            BIGINT      NOT NULL,
    week_start           DATE        NOT NULL COMMENT 'ISO 周周一（UTC）',
    new_questions        INT         NOT NULL,
    new_answers          INT         NOT NULL,
    accepted_answers     INT         NOT NULL,
    unresolved_questions INT         NOT NULL COMMENT '课程当前未解决存量（无采纳答案）',
    high_gap_count       INT         NOT NULL COMMENT '该周活跃问题中 HIGH 级困惑点数量',
    generated_at         DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_weekly_report (course_id, week_start)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE dis_weekly_report_tag (
    report_id      BIGINT      NOT NULL,
    tag            VARCHAR(30) NOT NULL,
    question_count INT         NOT NULL,
    PRIMARY KEY (report_id, tag)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
