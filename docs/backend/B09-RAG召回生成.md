# B09 · RAG 召回生成（AI 编排）

> 批次信息：B09（基于 B08 分支 `feat/backend-b08-rag-knowledge-base` 的 `4b4cd0e` 续开发）
> 完成日期：2026-12-03 ｜ 分支：`feat/backend-b09-rag-generation`（从 B08 重切）
> 验证基线：`mvn -B test` 32 模块全绿（含 ArchUnit）；`pytest` 15 例全绿；`mvn -B verify` 见第 8 节。

## 1. 批次信息

| 项 | 内容 |
|---|---|
| 目标 | 把 B08 骨架填成完整 RAG 召回生成闭环：学生发起 → Python 推理 → Java 终审 → 草稿落库 |
| 范围 | `backend/co-qa`（发布语言扩展）、`backend/co-ai`（六模块）、`backend/ai-service`（Python agent） |
| 不做 | 草稿审核（B10）、反馈闭环（B10）、AI 发奖励（永远不做） |

## 2. 背景与目标

B08 完成了分层反转骨架（Java 业务主脑 + Python 推理子脑）与资料入库链路。B09 实现"召回生成"：
学生对自己课程内的问题发起 AI 生成，Python langgraph 编排「检索 → 证据充分性判断 → 生成/拒答 →
引用校验」，结果经 MCP 唯一写入口提交，Java 终审后落 **PENDING 草稿**——不写 `qa_answer`、
学生不可见、不发奖励，由 B10 审核队列消费。

## 3. 改动清单（按层）

### co-qa（跨上下文，用户拍板"都改"）
- `co-qa-api/QuestionRef`：新增 `long version` 字段（发布语言，供 AI 幂等/STALE 判定）。
- `co-qa-api/AnswerRef`（新增）：认证答案只读投影（id/questionId/body/score/endorserId/deleted）。
- `co-qa-api/QaQueryApi`：新增 `findEndorsedAnswers(questionId)` 只读方法。
- `co-qa-application/QaQueryApiImpl`：注入 `QaReadModel`，实现认证答案查询（读模型 + endorsedBy 过滤）；`toRef` 补传 `q.version()`。
- 测试夹具（DiscoveryFixtures/ReputationFixtures 的 StubQa）：编译适配——构造补 `version=1L`、补 `findEndorsedAnswers` 空实现。**未改任何测试断言。**

### co-ai-domain
- `AiRunRepository`（新增端口）：save/findById/findByIdempotencyKey。
- `DraftStatus`（新增枚举）：PENDING/APPROVED/REJECTED。
- `AnswerDraft`（新增聚合）：终审通过后的草稿，PENDING 初始态，approve/reject 预留 B10。
- `AnswerDraftRepository`（新增端口）：save/findByRunId。
- `CourseChunkLookup`（新增端口）：证据块归属校验（终审最后防线）。

### co-ai-application
- `ChunkMeta` / `ChunkIngestPort`（新增）：分块登记契约（B09 打通 B08 缺口，见第 9 节）。
- `ChunkView` / `CourseChunkReader`（新增）：load_chunk 工具的只读端口。
- `AiRunView` / `SubmitDraftCommand`（新增）：查询投影与提交命令。
- `AiInferenceClient`（新增端口）：Java→Python REST 推理通道。
- `AiRunService`（新增，终审核心）：enqueue（成员资格/幂等 AI-4008/QUEUED）、markRunning、
  **submitDraft 终审链**（actor→RUNNING→STALE AI-4011→sufficient 标记→证据/引用归属课程→引用⊆证据集→落 PENDING 草稿+succeed）、insufficientEvidence、fail、get（requester/教师/admin）、assertToolAccess（MCP 严格校验 AI-4010）。
- `MaterialService`：新增 `replaceChunks`；构造注入 `ChunkIngestPort`。

### co-ai-infrastructure
- `AiRunJpaEntity`/`AiRunJpaRepository`/`AiRunRepositoryAdapter`：`from()` 区分 insert（id=0）/update（带 id）。
- `AnswerDraftJpaEntity`/`AnswerDraftJpaRepository`/`AnswerDraftRepositoryAdapter`。
- `ChunkJpaEntity`/`ChunkJpaRepository`/`ChunkIngestAdapter`：ai_chunk 有了 Java 侧写入方。
- `CourseChunkLookupAdapter`/`CourseChunkReaderAdapter`：JdbcTemplate 只读 ai_chunk（无 JPA 聚合，KISS）。
- `http/AiInferenceClientAdapter`：RestClient POST `<ai-service>/ai-runs`，带 `X-Internal-Token`。
- Flyway `V202612020004__ai_b09_run_draft.sql`：`ai_run` + `ai_answer_draft`（逻辑外键、ai_ 前缀）。

### co-ai-interfaces
- `AiTools`（新增）：4 个 `@Tool`——`find_course_materials` / `load_chunk` / `find_endorsed_answers`（只读）+ `submit_answer_draft`（唯一写入口）。每个入口 `assertToolAccess(runId, actorId)` 校验任务归属（AI-4010）。**无任何投票/采纳/发积分工具。**
- `AiMcpConfig`（新增）：`MethodToolCallbackProvider.builder().toolObjects(aiTools)`（Spring AI 1.0.0 API，已 javap 核实）。
- `AiRunController`（新增）：`POST /api/v1/questions/{id}/ai-runs`（202 + 事务外 dispatch，失败回滚为 FAILED）、`GET /api/v1/ai-runs/{id}`、`POST .../feedback`（B10 桩，501）。
- `AiRunInternalController`（新增）：`/api/internal/ai-runs/{id}/fail`、`.../insufficient`（Python 回调）。
- `MaterialInternalController`：新增 `POST /api/internal/materials/{id}/chunks`（登记分块返回自增 ID）。
- `AiToolsTest`（新增 5 例）：跨课程块拒绝、问题不匹配拒绝、正常路径、委托校验。

### ai-service（Python）
- `app/agent/llm.py`：`ChatOpenAI` 接 DeepSeek（D4 真模型）。
- `app/agent/tools.py`：`JavaMcpTools`（langchain-mcp-adapters 0.1.14 SSE，按名调用）+ `report_failure`/`report_insufficient`（内部 REST 回调）。
- `app/agent/graph.py`（核心）：langgraph `StateGraph`——`retrieve → judge_evidence →(sufficient?) generate → verify_citations → submit_draft / reject`。**LLM 固定 2 次调用**（结构化判断 + 结构化生成），引用过滤幻觉 chunk_id，全部依赖注入可 mock。
- `app/api/runs.py`：P0 占位改真实入口——契约对齐 dispatch（run_id/question_id/course_id/question_version/actor_id/question_title），内部令牌校验，**受理即 202**，组件构造与推理全在 BackgroundTasks。
- `app/rag/store.py`：`upsert` 增加 `chunk_ids` 参数，payload 记录 MySQL `chunk_id`（引用对应键）。
- `app/rag/pipeline.py`：增加 `chunk_sink` 回调（分块先落 Java 拿自增 ID，再写 Qdrant）。
- `app/api/materials.py`：`_pipeline` 接上 chunk_sink → Java `/api/internal/materials/{id}/chunks`。
- 测试：`tests/test_agent.py`（5 例：充分路径/幻觉过滤/全幻觉→failed/拒答/异常兜底）、`test_health.py` 更新契约（202+令牌+403）、`test_pipeline.py` FakeStore 兼容。

### 配置
- `application.yml`：新增 `co.ai.inference.base-url`（默认 `http://localhost:8000`，容器注入 `AI_SERVICE_BASE_URL`）。

## 4. API 变更

| 端点 | 方法 | 说明 |
|---|---|---|
| `/api/v1/questions/{questionId}/ai-runs` | POST | 学生发起（成员资格；幂等键 `q:v:u`）；202 + AiRunView |
| `/api/v1/ai-runs/{id}` | GET | 状态查询（requester/教师/admin） |
| `/api/v1/ai-runs/{id}/feedback` | POST | B10 桩（501） |
| `/api/internal/materials/{id}/chunks` | POST | Python 登记分块 → 返回自增块 ID（内部令牌） |
| `/api/internal/ai-runs/{id}/fail` | POST | Python 回调 FAILED（内部令牌） |
| `/api/internal/ai-runs/{id}/insufficient` | POST | Python 回调 INSUFFICIENT_EVIDENCE（内部令牌） |
| MCP `/sse` + `/mcp/message` | — | 4 个工具（见第 3 节 AiTools） |

## 5. 数据库变更

`V202612020004__ai_b09_run_draft.sql`（逻辑外键、ai_ 前缀）：
- `ai_run`：question_id/question_version/course_id/requester_id/status/idempotency_key（唯一）/created_at。
- `ai_answer_draft`：run_id（唯一）/question_id/content（TEXT）/citations_json/evidence_version/status/created_at。

## 6. 错误码

| 码 | 语义 |
|---|---|
| AI-4006 | 问题/AI 任务不存在（含已删除） |
| AI-4008 | 幂等冲突（同问题版本重复发起） |
| AI-4009 | 引用不在授权证据集 / 证据块不属于任务课程 / 证据不足却提交 |
| AI-4010 | MCP/提交 actor 不是任务请求者 |
| AI-4011 | STALE：问题版本在推理期间变更，草稿作废（任务置 FAILED） |

## 7. 设计决策与偏差

- **采纳方案**：E1–E8 全部按 B09 方案落地（分层反转、幂等、异步、双层引用校验、草稿隔离）。
- **偏差 1（如实记录）**：方案 Step 1 预期从 `QaQueryApi` 取问题版本——实际 `QuestionRef` 无 version，经用户确认后**扩展发布语言**（新增字段 + `findEndorsedAnswers`），波及 2 个测试夹具（编译适配，未动断言）。
- **偏差 2（B08 缺口补齐）**：B08 只建了 `ai_chunk` 表无写入方、Qdrant payload 无 MySQL 块 ID——B09 以"Python 分块→回调 Java 登记→ID 写入 Qdrant payload"打通，Java 成为引用校验真相源。
- **取舍**：`QuestionRef` 仍无正文 body，检索 query 用问题标题（embedding 对短文本有效）；认证答案作为补充上下文进 prompt，但**引用只指向课程资料 chunk**（避免 chunk/answer 两套引用命名空间）。
- **减法**：`ai_run.error_code`/`model_prompt_version` 字段未落地（FAILED 状态足以表达，YAGNI）。

## 8. 验证结果

- `mvn -B test`：**32 模块全绿**（新增 AiRunServiceTest 7 例、AiToolsTest 5 例），ArchUnit FF-1~FF-6 通过。
- `pytest`：**15 例全绿**（agent 5 例 + pipeline/chunker/health/store 10 例），LLM/Qdrant 全 mock。
- `mvn -B verify`：Flyway 14 个迁移（含本批 V202612020004）应用成功、Spring 装配含 MCP Server/RestClient；IT 仍是既有 4 条基线缺陷（与 B07/B08 一致，非本批引入）。
- 外部依赖（前期已实测）：Qdrant Cloud Seoul 端到端语义检索 ✅、DashScope embedding ✅、DeepSeek ✅。

## 9. 遗留事项

1. **端到端联调未做**：Java 与 Python 全链路（真实发起→MCP→终审→草稿）需要两服务同时起 + 真实课程数据，建议 compose 起服务后手动联调一次（本批以单测+装配验证为界）。
2. B10：审核队列消费 PENDING 草稿（approve/reject 行为已预留）；反馈端点当前 501。
3. `find_endorsed_answers` 读模型上限 200 条（页大小）；超长资料列表分页未做（课程项目量级可接受）。
4. SSE MCP 联调需 Java 服务先起（Python `get_tools()` 连接失败会在推理时 fail，回调置 FAILED，不会悬挂）。
