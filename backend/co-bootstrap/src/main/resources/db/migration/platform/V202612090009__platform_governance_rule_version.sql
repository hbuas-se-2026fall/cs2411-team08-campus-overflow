-- B12-2 治理规则版本表（平台级，只读快照）。
-- 目的：审计日志回答「谁做了什么」，本表回答「当时依据哪一版规则参数」——
-- 例如举报为何被自动隐藏、两条问题为何被判为重复候选。
-- 规则阈值随代码发布（枚举/常量），因此新版本由发布时的迁移脚本追加，不提供写接口，避免库与代码漂移。
CREATE TABLE governance_rule_version (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    rule_key       VARCHAR(64)  NOT NULL COMMENT '规则域标识，与代码中的策略常量对应',
    rule_name      VARCHAR(64)  NOT NULL COMMENT '展示名',
    version        VARCHAR(20)  NOT NULL COMMENT '语义版本，如 1.0.0',
    summary        VARCHAR(200) NOT NULL COMMENT '一句话说明该版本做了什么',
    parameters     VARCHAR(500) NULL COMMENT '生效参数的 JSON 快照',
    effective_from DATETIME(6)  NOT NULL COMMENT '生效时间（含）',
    created_at     DATETIME(6)  NOT NULL,
    created_by     BIGINT       NULL COMMENT '登记人；随发布落库的基线版本为空',
    PRIMARY KEY (id),
    UNIQUE KEY uk_rule_version (rule_key, version),
    KEY idx_rule_effective (rule_key, effective_from)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 基线版本：每条规则的首个版本即它上线时的参数，参数值与代码常量一致
-- （ReportService.MERGE_WINDOW_HOURS、ReviewReminderScanner.TIMEOUT_HOURS、
--   KnowledgeGapPolicy.HIGH_THRESHOLD/MEDIUM_THRESHOLD、DuplicateCandidatePolicy.DEFAULT_MIN_SIMILARITY）。
INSERT INTO governance_rule_version
    (rule_key, rule_name, version, summary, parameters, effective_from, created_at, created_by)
VALUES
    ('duplicate_candidate', '重复问题候选', '1.0.0',
     '标题字符二元 Jaccard 相似度达到阈值即列为候选，等待人工确认，不自动合并',
     '{"minSimilarity":0.5}', '2026-12-09 00:00:00.000000', NOW(6), NULL),
    ('knowledge_gap', '课程困惑点分级', '1.0.0',
     '按低分、零回答、未采纳聚合困惑点：得分 ≥60 为高、≥30 为中，其余为低',
     '{"highThreshold":60,"mediumThreshold":30}', '2026-12-09 00:00:00.000000', NOW(6), NULL),
    ('report_dedup', '举报去重合并', '1.0.0',
     '同一（目标, 原因）在窗口内重复举报合并计数，不重复登记审核任务',
     '{"mergeWindowHours":24}', '2026-09-01 00:00:00.000000', NOW(6), NULL),
    ('review_reminder', '审核超时提醒', '1.0.0',
     '审核任务超过时限后按桶聚合提醒教师，避免举报堆积漏处理',
     '{"timeoutHours":24,"bucketHours":24}', '2026-09-01 00:00:00.000000', NOW(6), NULL);
