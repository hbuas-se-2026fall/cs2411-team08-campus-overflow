# 后端修改记录（Backend Change Log）

本目录按**开发批次**记录 `backend/` 的每一次修改，用于团队内部追溯「改了什么、为什么改、怎么验证」。
前端改动不在此记录；设计与任务规划见 `.workbuddy/tasks/`（本地，不提交 GitHub）。

## 记录约定

- **一批一文档**：每完成一批后端开发，新增一份 `BXX-中文短名.md`；批次较大时拆为 `BXX-1`、`BXX-2`。
- **文件名用中文短名**：编号前缀（`B01-`、`B04-1-` 等）保证排序稳定，短名用中文概括本批主题。
- **先方案、后代码**：每批先在 `.workbuddy/tasks/` 出方案，确认后实施；方案里与实际落地有偏差的，在本文档「设计决策」里如实记录。
- **必含章节**：批次信息 / 背景与目标 / 改动清单（按层）/ API 变更 / 数据库变更 / 错误码 / 设计决策 / 验证结果 / 遗留事项。
- **只改 backend**，不动任何既有测试断言；git 操作（add/commit/push/分支）由提交人亲自执行。

## 批次索引

| 文档 | 批次 | 日期 | 主题 | 对应提交 |
| --- | --- | --- | --- | --- |
| [B01-平台运行基础.md](B01-平台运行基础.md) | B01 | 2026-11-04 | 平台运行基础：请求追踪、异常映射、幂等、异步任务、权限缓存、内部认证 | `fa278b5` |
| [B02-账号与个人资料.md](B02-账号与个人资料.md) | B02 | 2026-11-04 | 账号与个人资料：资料双视图、昵称唯一、登录限流 429 | `fa278b5` |
| [B03-课程生命周期与成员权限.md](B03-课程生命周期与成员权限.md) | B03 | 2026-11-04 | 课程生命周期：归档/重开、成员软删除、授权与权限失效 | `fa278b5` |
| [B04-1-问答核心.md](B04-1-问答核心.md) | B04-1 | 2026-11-12 | 问答核心：清零 co-qa 全部 30 处 S2 TODO | `c79fbc1` |
| [B04-2-问题状态机与采纳复核.md](B04-2-问题状态机与采纳复核.md) | B04-2 | 2026-11-19 | 问题状态机、撤销采纳、教师复核、认证历史、回答来源与分页 | `4012abe` |
| [B05-声誉积分与冲正.md](B05-声誉积分与冲正.md) | B05-1 | 2026-11-23 | 清零 S3 全部 71 处 TODO：声誉账本、悬赏结算、徽章、搜索投影、通知基线 | `f7e8c48` |
| [B05-2-撤销冲正与积分分账.md](B05-2-撤销冲正与积分分账.md) | B05-2 | 2026-11-25 | 撤销冲正闭环、`reverses_event_id`、声誉/积分分账、`/users/me/points` 双端点、展示下限 0 | `69643a8` |
| [B06-悬赏与课程预算.md](B06-悬赏与课程预算.md) | B06 | 2026-11-25 | 悬赏资金来源分账、幂等与并发终态、课程预算双端点、问题删除退款、待追回复核 | `36354cf` |
| [B07-搜索通知排行榜.md](B07-搜索通知排行榜.md) | B07 | 2026-12-02 | 搜索课程可见性过滤、推荐曝光/点击明细、通知补订阅（撤销/成员移除）与 accessible 标记、课程贡献流水与课程/角色排行榜、榜单重建 | 待提交 |
| [B08-Python骨架与RAG知识库.md](B08-Python骨架与RAG知识库.md) | B08 | 2026-12-02 | Python ai-service 骨架 + co-ai 六模块、资料入库（MarkItDown 分块/阿里 embedding/Qdrant）、Spring AI MCP 版本定案、分层反转架构 | `4b4cd0e` |
| [B09-RAG召回生成.md](B09-RAG召回生成.md) | B09 | 2026-12-03 | AI 任务终审闭环（enqueue 幂等/STALE/双层引用校验）、MCP 4 工具（3 只读+唯一写入口）、langgraph agent（DeepSeek 证据判断/生成/拒答）、草稿不进学生结果不发奖励、ai_chunk 写入链路打通 | `84a244e` |
| [B09-1-端到端联调修复.md](B09-1-端到端联调修复.md) | B09-1 | 2026-12-03 | 两服务真实联调暴露 10 项缺陷修复：MCP 端点令牌保护、camelCase 契约、入库自动派发、HTTP/1.1 强制、updated_at 空值、批量删除防冲突、实体 save 丢 id、status 列扩长、DashScope 分批、异常日志 | `17f5fff` |
| [B10-1-资料版本与来源失效闭环.md](B10-1-资料版本与来源失效闭环.md) | B10-1 | 2026-12-07 | 资料版本/来源哈希/失效时间入 MySQL 与 Qdrant payload；新版本处理中旧版本有效、发布时原子失效；停用/删除清 Qdrant 向量；SourceUsagePolicy 外发许可；终审与 load_chunk 过滤失效来源 | `4650875` / `8badd03` |
| [B10-2-教师审核队列与草稿发布.md](B10-2-教师审核队列与草稿发布.md) | B10-2 | 2026-12-08 | 审核队列三表 + ReviewTask 乐观锁；草稿/拒答终态同事务入队；通过时发布 `AI_ASSISTED` 正式回答（审核教师署名）+ 修订留痕 + Outbox 通知；feedback 501 桩换真实入口；实机闭环验证通过 | `73ed8d2` |
| [B10-3-举报与来源失效复核.md](B10-3-举报与来源失效复核.md) | B10-3 | 2026-12-09 | 举报建单/24h 去重合并；资料停用/换版反查已发布答案生成 SOURCE_INVALID；24h 超时扫描分页去重提醒；请求补充/重新处理；HIDE/RESTORE/MODERATE_KEEP 治理事件与举报状态闭环；实机闭环验证通过 | `45e4640` / `caca0fd` |
| [B10-4-治理事件消费链.md](B10-4-治理事件消费链.md) | B10-4 | 2026-12-09 | bootstrap 事件桥翻译 ai→qa 治理请求；qa 独立隐藏标记与内容隐藏/恢复；reputation 按目标统一冲正奖励（恢复不重奖）；discovery 搜索投影隐藏/恢复；全链路按 eventId 幂等；实机 smoke test 修复 outbox eventId 冲突 P0 并补回归防线；单测 345 条、IT 7/7 全绿 | `edef7aa` / `b96b439` |
| [B11-1-课程困惑点.md](B11-1-课程困惑点.md) | B11-1 | 2026-12-09 | 困惑点规则引擎（无回答/未采纳/负分/标签聚集，可解释分值与分级）；投影实时计算不落统计表；跟进标记覆盖写与撤销；仅教师/助教/管理员可见；单测 366 条、IT 7/7 | `1e9b64a` |
| [B11-2-课程周报.md](B11-2-课程周报.md) | B11-2 | 2026-12-09 | ISO 周窗口值对象 + 周报快照（course+week 幂等，`ON DUPLICATE KEY` 原子落表）；qa 侧新增 `QaActivityApi` 统计新增问题/回答/采纳；`highGapCount` 复用困惑点判定；未结束的周拒绝生成 | `1e9b64a` |
| [B11-3-重复问题候选.md](B11-3-重复问题候选.md) | B11-3 | 2026-12-09 | 标题字符二元 Jaccard 判定重复（可解释、零依赖）；扫描/列表/忽略三端点，扫描幂等且不唤回已忽略；`dis_duplicate_candidate` 一对问题一行；合并单独立批 | `1e9b64a` |
| [B12-1-审计查询.md](B12-1-审计查询.md) | B12-1 | 2026-12-09 | 平台表 `audit_log` 首次开只读查询接口（多维度过滤 + 分页 + 倒序 + 动作下拉）；`idx_audit_created` / `idx_audit_target` 两条检索索引；仅管理员（URL 层 + 应用层双校验）；时间方向与 366 天跨度校验；单测 411 条、IT 14/14 | `928be7e` |
| [B12-2-角色变更审计与规则版本.md](B12-2-角色变更审计与规则版本.md) | B12-2 | 2026-12-09 | 角色变更补必填 `reason`（应用层 `ID-1018` 统一 422）并写入审计 detail「旧 -> 新：原因」；新增平台表 `governance_rule_version` + 4 条基线，`GET /admin/governance/rules` 返回当前生效版本与变更历史（未来生效版本自动切换）；单测 429 条、IT 23 条 | `928be7e` |
| [B12-3-举报管理端.md](B12-3-举报管理端.md) | B12-3 | 2026-12-09 | 管理端跨课程巡检举报（状态/类型/原因/课程/时间五维过滤 + 分页倒序）与两个终态动作（驳回/受理，写审计）；`idx_ai_report_status_created` 补索引；仅管理员；单测 420 条、IT 20/20 | `928be7e` |
| [B13-1-问题合并能力.md](B13-1-问题合并能力.md) | B13-1 | 2026-12-09 | 问答侧合并能力（未接 HTTP）：`QuestionMergePolicy` 纯规则、行锁 + 定向 SQL 迁移回答/评论/问题票、同人双票保留目标票并留痕 `dropped_votes`、计数按行重算、`qa_question.merged_into` + `qa_question_merge` 留痕；`MergeQuestionsApi` 供 discovery 在 B13-2 调用；单测 445 条、IT 30/30 | 待提交 |
| [B13-2-候选确认合并.md](B13-2-候选确认合并.md) | B13-2 | 2026-12-09 | 候选新增终态 `MERGED`（PENDING→MERGED，两终态互斥且幂等）；`POST /api/v1/questions/{id}/merge`（路径为保留目标）；候选由问题对反查、条件更新 `WHERE status='PENDING'` 兜并发、悬赏走 `dis_search_doc.bounty_open` 投影 + qa 兜底；`DIS-1012/1014/1015/3004` 新增；单测 465 条、IT 37/37 | 待提交 |
| [B13-3-合并事件与源题跳转.md](B13-3-合并事件与源题跳转.md) | B13-3 | 2026-12-09 | `QuestionMergedEvent` 消费：搜索投影删源题（`markDeleted`）、源题作者收 `QUESTION_MERGED` 通知（跳目标题）；详情按 ID 直读已合并问题并返回 `mergedIntoQuestionId`，权限置 NONE；列表仍排除软删；B13 整批收口 | 待提交 |
| [B14-1-AI参考来源.md](B14-1-AI参考来源.md) | B14-1 | 2026-12-09 | 补齐 `AnswerSource.AI` 断链：发布语言新增 `AiAnswerOrigin`，教师原样发布草稿 → `source=AI`（前端「AI 参考」区），教师改过正文 → `AI_ASSISTED`；正文等价只归一换行/行尾空白；无迁移、无新端点；单测 470 条、IT 37/37；**实机闭环两条分支验证通过**（原样发布 `source=AI`、改稿 `AI_ASSISTED`） | 待提交 |
| [B14-2-失败可重试与任务悬挂治理.md](B14-2-失败可重试与任务悬挂治理.md) | B14-2 | 2026-12-10 | 修三处叠加缺陷：`runs.py` 把组件构造包进 `try`（否则异常逃逸、任务永久 RUNNING）、`QdrantClient` 加 `timeout=30` 且 payload 索引每进程只建一次、`AiRunStatus.retryable()` 让 `FAILED`/`CANCELLED` 可重新发起（键 `q:v:u:r{n}`，首次格式不变）；前端失败态给「重新生成」；无迁移、无新端点、无新错误码；单测 471 条、IT 37/37；**实机验证重试 202 → SUCCEEDED → 审核入队，已产出后仍 409** | 待提交 |
| [B15-禁止自答自采纳.md](B15-禁止自答自采纳.md) | B15 | 2026-12-16 | 领域层禁止任何人采纳自己写的回答（含教师/助教/管理员），新增 `QA-1042`（422）与双向角色单测；无 API/数据库变更；477 项单测全绿 | 待提交 |

> B01–B03 三批合并在同一个提交 `fa278b5`（分支 `feature/user-login`）中；B04-1 单独提交于 `feat/backend-b04-qa-core`（`c79fbc1`）；B04-2 同分支后续提交 `4012abe`。B05-1 提交于 `f7e8c48`、B05-2 提交于 `69643a8`（均在分支 `feat/backend-b05-reputation-ledger`）；B06 提交于 `36354cf`（分支 `feat/backend-b06-bounty-budget`）；B08 提交于 `4b4cd0e`（分支 `feat/backend-b08-rag-knowledge-base`）；B09 提交于 `84a244e`、B09-1 提交于 `17f5fff`（分支 `feat/backend-b09-rag-generation`）；B10-1 提交于 `4650875`、其实机修复提交于 `8badd03`（分支 `feat/backend-b10-ai-governance`）。B07 仍在工作区、尚未提交；B10-2 提交于 `73ed8d2`；B10-3 提交于 `45e4640` 并随 PR #20 合并入 main（`caca0fd`，冲突修复 `d879874` / `bd5ab66`）；B10-4 提交于 `edef7aa` 并随 PR #21 合并入 main（`b96b439`）。B11 整批（B11-1 困惑点 / B11-2 周报 / B11-3 重复候选）已提交并推送至 `feat/backend-b11-clarity`（`1e9b64a`）；B12 整批（B12-1 审计查询 / B12-2 角色变更审计与规则版本 / B12-3 举报管理端）已随 PR #23 合并入 main（`928be7e`，修复提交 `816e1a2`）。B13 整批（B13-1 问题合并能力 / B13-2 候选确认合并 / B13-3 合并事件与源题跳转）已开发完成，待提交。B14-1（AI 参考来源区分：`AiAnswerOrigin` 发布语言 + `Answer.publishAi`，教师原样发布 → `source=AI`、改过 → `AI_ASSISTED`）同分支待提交。B14-2（失败可重试与任务悬挂治理：`runs.py` 组件构造兜底 + `QdrantClient` timeout/索引复用 + `AiRunStatus.retryable()` 放行 `FAILED`/`CANCELLED`，前端补「重新生成」）同分支待提交。B15（禁止自答自采纳：`Question.accept` 校验回答作者≠操作者，任何人含管理者均禁止，新增 `QA-1042` 与两条单测）待提交。

## 全局约束（所有批次共同遵守）

- **架构**：Java 21 + Spring Boot 3.4.5，Maven 多模块模块化单体；DDD 限界上下文 + 六边形分层（interfaces / application / domain / infrastructure / bootstrap）。
- **ArchUnit FF-1~FF-6**：领域层纯 Java 零框架依赖；依赖由外向内；跨上下文只经 `*.api` 发布语言；上下文无环；JPA 实体与领域对象分离（ADR-008）；表名前缀 `id_ / qa_ / rep_ / dis_`。
- **设计原则**：SOLID、包内聚/耦合原则，以及 SCP / KISS / DRY / YAGNI / SoC / POLA / LoD（源自《软件设计原则》上、下篇）。
- **工作方式**：以测试为规格（红→绿→重构），不改已有测试断言。
- **关键 ADR**：事务性发件箱、Redis 服务端会话（非 JWT）、声誉只追加账本 + 对账、MySQL ngram 全文检索、软删除、OpenAPI 契约优先。

## 当前进度

- 已完成：B01–B03（P0 身份/课程平台能力）、B04-1（co-qa 的 S2 全部 30 处 TODO）、B04-2（问答治理增强）、B05-1（S3 全部 71 处 TODO 清零）、B05-2（撤销冲正与积分分账，**B05 整批收口**）、B06（悬赏与课程预算）、B07（搜索可见性/推荐反馈/通知补全/课程排行榜）、B08（Python ai-service 骨架 + co-ai + 资料入库）、**B09（RAG 召回生成：MCP 4 工具 + langgraph agent + Java 终审；草稿不进学生结果、不发奖励）**、**B09-1（端到端联调修复 ×10，全链路验证通过：上传→入库→发起→检索→生成→终审→PENDING 草稿；SUCCEEDED/INSUFFICIENT_EVIDENCE/幂等 409 均实测）**、**B10-1（资料版本与来源失效闭环：版本/哈希/失效时间、Qdrant 清理、SourceUsagePolicy、终审与 load_chunk 过滤失效来源）**、**B10-2（教师审核队列与草稿发布：ReviewTask 乐观锁、AI_ASSISTED 正式回答、修订留痕、幂等通知、学生可见；实机闭环验证通过）**、**B10-3（举报与来源失效复核：举报去重合并、SOURCE_INVALID 反查入队、超时分页去重提醒、请求补充/重新处理、治理事件与举报状态闭环；实机闭环验证通过）**、**B10-4（治理事件消费链：bootstrap 事件桥翻译 ai→qa 治理请求、qa 独立隐藏标记与内容隐藏/恢复、reputation 按目标统一冲正奖励、discovery 搜索投影隐藏/恢复、全链路按 eventId 幂等；实机 smoke test 修复 outbox eventId 冲突 P0 并新增 `OutboxLikeEvents` 回归防线；单测 345 条全绿、`mvn clean verify` 33 模块 BUILD SUCCESS、IT 7/7）**，B10 整批（B10-1~B10-4）开发与验证收口并随 PR #21 合并入 main；**B11-1（课程困惑点：投影实时计算的规则引擎，可解释分值与分级、共性难点标签、跟进标记覆盖写与撤销；仅教师/助教/管理员可见；单测 366 条、IT 7/7、实机接口验证通过）**、**B11-2（课程周报：ISO 周窗口、qa 活动统计发布语言 `QaActivityApi`、course+week 幂等快照；实机验证 latest/指定周/未结束周拒绝/权限 403）**、**B11-3（重复问题候选：标题 bigram Jaccard 判定、扫描幂等不唤回已忽略、忽略幂等；实机验证 0 误报 + 近似同题命中 similarity=1.0）**，B11 整批（B11-1~B11-3）开发与实机验证收口并已提交推送（`1e9b64a`，分支 `feat/backend-b11-clarity`）；**B12-1（审计查询：平台表 `audit_log` 只读查询接口，action/actorId/targetType/targetId/时间范围五维过滤 + 分页倒序 + 动作下拉；仅管理员；`idx_audit_created`/`idx_audit_target` 补索引；单测 411 条全绿、`mvn clean verify` 33 模块 BUILD SUCCESS、IT 14/14；实机验证 200/422/401/403 与分页裁剪）**、**B12-2（角色变更审计与规则版本：`reason` 必填并写入审计、平台表 `governance_rule_version` + 只读版本端点，支持预发布版本按 `effective_from` 自动切换）**；B12 整批已提交（`928be7e`），评审指出举报巡检分页按非唯一 `created_at` 排序、IT 顺序断言失败，已由 `816e1a2` 改为 `ORDER BY id DESC`，单测 429 条、IT 23/23 全绿；**B13-1（问题合并能力：`QuestionMergePolicy` 规则纯函数 + `MergeQuestionsApi`，按 id 升序行锁、回答/评论/问题票迁移、同人双票保留目标票、计数按行重算、`merged_into` + `qa_question_merge` 留痕）**、**B13-2（候选确认合并：`DuplicateStatus` 新增 `MERGED` 与两终态互斥、`POST /api/v1/questions/{id}/merge`（路径为保留目标）、候选按问题对反查 + 条件更新兜并发、悬赏走 `dis_search_doc.bounty_open` 投影且 qa 侧兜底、`DIS-1012/1014/1015/3004` 新增）**、**B13-3（合并事件消费与跳转：搜索投影删源题、源题作者收 `QUESTION_MERGED` 通知、详情按 ID 直读已合并问题并返回 `mergedIntoQuestionId`、权限置 NONE；单测 465 条、IT 37/37）**，B13 整批开发完成，待提交；**B14-1（AI 参考来源区分：发布语言新增 `AiAnswerOrigin`，`Answer.publishAi` 与 `publishAiAssisted` 共用私有工厂，`ReviewTaskService` 按正文等价判定——教师原样发布 → `source=AI` 进「AI 参考」区，改过正文 → `AI_ASSISTED`；无迁移、无新端点；单测 470 条、IT 37/37）**，与 B13 同分支待提交。
- 基线状态：`TODO(S2)` / `TODO(S3)` 在 `backend/` 内已全部清零，`mvn -B test` 全 **32 模块** SUCCESS（含 co-ai 六模块与 ArchUnit）；`pytest` **17 例**全绿。
- B15（2026-12-16）：采纳规则新增领域不变量「任何人都不能采纳自己写的回答」，`QA-1042` 映射 HTTP 422；`co-qa-domain` / `co-qa-application` 全绿，`mvn verify` 累计 477 项测试 0 失败，打包步骤因运行中的后端占用 jar 未完成（非代码问题），详见 [B15-禁止自答自采纳.md](B15-禁止自答自采纳.md)。
- 覆盖率门禁：`co-identity-domain` / `co-qa-domain` / `co-reputation-domain` / `co-discovery-domain` / **`co-ai-domain`（B10-3 verify 通过）** 均 `domain.coverage.minimum=0.70`；`co-reputation-domain` 实测 92.54%。
- 账本形态：`rep_ledger` 单表只追加，用 `ReputationReason.Currency` 区分声誉/积分；`reverses_event_id` 记录冲正关联；FF-8 对账只统计 REPUTATION 币种。课程预算走 `rep_course_budget` + `rep_budget_adjustment`；待追回走 `rep_points_recovery`；**课程贡献走 `rep_course_contribution`（B07），课程榜由该表时间窗 SUM 得出，不由全局分反推**。
- 悬赏：`rep_bounty` 带 `source_type/source_id/command_key/disputed/open_slot`，`uk_bounty_open_question` + `uk_bounty_command` + `tryAward/tryExpire` 条件更新共同保证幂等与并发终态；`BOUNTY_AWARDED` 维持 REPUTATION 币种不变。
- 搜索可见性（B07）：`dis_search_doc.course_id` 非空 = 仅课程成员可见；`SearchVisibility` 由应用层按 Actor 解析（匿名/登录/管理员）后传入 SearchPort，SQL 分页前过滤。
- 通知（B07）：订阅扩至 9 个事件（新增采纳撤销/认证撤销/成员移除）；列表带 `accessible` 标记（目标删除/无权限 → false，不泄露摘要）；`MemberRemovedEvent` 由 co-identity 经 outbox 发布。
- 排行榜（B07）：`GET /leaderboard` 支持 `courseId`（课程贡献榜）与 `role` 过滤；`POST /admin/leaderboard/rebuild` 由账本流水重放周/月/学期 Redis 榜（幂等）。
- **AI 上下文（B08）**：新增 `co-ai` 六模块 + `backend/ai-service/`（Python FastAPI/langgraph）。**分层反转**：Java 业务主脑（资料/AI 任务状态机、权限、事务、终审），Python 推理子脑（RAG 推理循环）。资料入库 `ai_material`/`ai_chunk` + Qdrant `ai_chunks`（course_id 隔离）；embedding 用阿里 DashScope（fallback TF-IDF）。Spring AI MCP **1.0.0 + SSE**（Boot 3.4.5 唯一兼容组合，不动 Boot 版本）。配置统一 `.env`（已 gitignore），B09 将接 MCP Server + langgraph agent 做召回生成。
- CI 现状：`SPRINT_MODULES` 仍停在 S2（co-shared-kernel + co-identity + co-qa 各子模块）。S3 已可纳入，但 `.github/workflows/ci.yml` 不在 `backend/` 内，需走 PR 由质量负责人推进。
- **既有 IT 缺陷**：`qa_question.updated_at` 空值导致的 FlowIT 409 已由 B09-1 修复（`Question.post/Answer.submit` 写入 `updatedAt=now`），B10 实机 verify 中 FlowIT 3/3 通过；`co-bootstrap` 的 `PlatformFoundationsIT` 两用例未开事务调 `MANDATORY` 方法仍需另开批次修复。
- AI（B10）：分层反转——Java 业务主脑（任务状态机/终审/草稿落库/审核发布），Python langgraph 推理子脑；MCP 仅 4 工具（3 只读 + `submit_answer_draft` 唯一写入口）；`ai_answer_draft` 不写 `qa_answer`、学生不可见、AI 不发奖励。B10-2 起：草稿/拒答终态生成 `ai_review_task`，教师审核通过后同事务发布 `qa_answer`（`source=AI_ASSISTED`、作者=审核教师）+ `ai_draft_revision` + `AnswerSubmittedEvent`；重复审核由 `expectedVersion` 拒绝（`AI-4017`）；学生反馈生成 `AI_FEEDBACK` 任务，不直接改分。跨上下文发布语言为 `AiAnswerPublishApi`（co-qa-api）。B10-3 起：举报/来源失效治理任务复用 `ai_review_task`，`ContentModerationRequestedEvent` 与 `ReviewReminderEvent` 从 `co-ai-api` 发布，co-ai 不直接改 qa/reputation。
- 后续：B10 整批（含 B10-4 治理事件消费链）已随 PR #20/#21 合并入 main——qa/discovery/reputation 通过 `ContentModerationAppliedEvent` 落地真实隐藏/恢复、搜索可见性切换与奖励冲正，经 bootstrap 事件桥避免上下文环。**B11 整批已完成待提交**：B11-1 困惑点（不落统计表、投影实时算）、B11-2 周报（`dis_weekly_report` 快照 + `QaActivityApi`）、B11-3 重复候选（本批只做候选与忽略）。B12 进展：B12-1 审计查询、B12-2 角色变更审计与规则版本、B12-3 举报管理端均已交付并提交（`928be7e` + 修复 `816e1a2`），待 PR 合并；B13 进展：B13 整批已交付（B13-1 `MergeQuestionsApi` + 行锁迁移 + 留痕；B13-2 候选 `MERGED` + `POST /questions/{id}/merge`；B13-3 搜索投影/通知/详情跳转），待提交。B11-3 的**合并**（转移回答/投票/采纳并重算声誉）单独立批；审计导出与保留策略（分区/归档）、`detail` 全文检索为后续增强；跨课程查重、O(n²) 比对的性能优化、`QaQueryApi.findAnswer` 严格校验、举报并发去重约束为后续增强。`application.yml` 已使用 `characterEncoding=UTF-8` 且默认 `DB_PORT=3307`；IT 缺陷（PlatformFoundationsIT 缺事务、updatedAt 空值）均已在 main 修复、verify IT 7/7；T4/T5 新需求仍待安排。
