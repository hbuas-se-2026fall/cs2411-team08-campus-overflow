-- B07：课程贡献流水（只追加）。课程榜由本表按时间窗 SUM 得出，不由全局声誉反推；
-- 与 rep_ledger 主账本解耦，冲正事件（撤销采纳/撤销认证）也以负 delta 追加，保证窗口求和与事实一致。
CREATE TABLE rep_course_contribution (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    user_id    BIGINT       NOT NULL,
    course_id  BIGINT       NOT NULL,
    event_id   VARCHAR(64)  NOT NULL COMMENT '来源集成事件 ID（幂等）',
    reason     VARCHAR(32)  NOT NULL COMMENT '对应 rep_ledger 的 ReputationReason',
    delta      INT          NOT NULL COMMENT '正为贡献、负为冲正',
    created_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_contribution_event (event_id, user_id, reason),
    KEY idx_contribution_course (course_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
