# B08 · Python 骨架与 RAG 知识库（P0 骨架 + P1 资料入库）

## 1. 批次信息
- 批次：B08（任务清单 T4 知识库方向的第一批）
- 日期：2026-12-02
- 范围：`backend/` 内；新增 `backend/ai-service/`（Python）与 `co-ai`（Java 六边形上下文）；前端不动
- 本批交付：P0 骨架 + P1 资料入库（RAG 知识库第一步）。**P2 召回生成（langgraph agent + RAG 问答）列为下一批 B09**
- 对应提交：待提交（工作区）

## 2. 背景与目标
- 任务清单 T4 定义 B08（课程资料与知识入库）、B09（AI 编排/RAG/相似问题）、B10（教师审核队列）。用户明确「第一步就做 RAG 知识库」，并要求顺序为「先定骨架 → B08 入库 → B09 召回生成」。
- 仓库此前零 Python 基础设施：无 `ai-service/`、无 Qdrant、compose 未挂。
- 用户追加三项架构决策：① agent 用 `langchain + langgraph`；② Java 做成 MCP 与 Python 通信；③ **分层反转**——Java 业务主脑（状态/权限/事务/账本/审核/终审），Python 推理子脑（RAG 推理循环），不采用「Python 单主脑」。
- 此批目标：落 Python 服务骨架与内部契约，跑通「课程资料上传 → 解析分块 → 阿里 embedding → 写 Qdrant → 状态回 READY」的知识库入库闭环。

## 3. 改动清单（按层）

### 3.1 Java 侧（co-ai，新建六模块）
- **父 POM**：`backend/pom.xml` 的 `<modules>` 加 `co-ai`，`<dependencyManagement>` 加 5 个 co-ai artifact；`co-bootstrap/pom.xml` 装配 `co-ai-interfaces` + `co-ai-infrastructure`。
- **domain（纯 Java）**：`MaterialStatus`（UPLOADED→PROCESSING→READY/PUBLISHED/FAILED/DISABLED 状态机）、`Material`（资料版本聚合）、`AiRunStatus` + `AiRun`（AI 任务状态机，为 B09 预留）、`MaterialRepository` 端口。`domain.coverage.minimum=0.70`。
- **application**：`MaterialService`（上传鉴权/状态机/发布/停用/回调）、`MaterialView`。授权经 `IdentityApi.canManageCourse` / `isCourseMember`，应用层不依赖 Spring Security。
- **infrastructure**：`MaterialJpaEntity` / `MaterialJpaRepository` / `MaterialRepositoryAdapter`（save 回填 ID，与既有适配器同构）。
- **interfaces**：`MaterialController`（`/api/v1/courses/{courseId}/materials` 等，默认 authenticated）、`MaterialInternalController`（`/api/internal/materials/{id}/ready|failed`，由 `X-Internal-Token` 守护，供 Python 回调）。
- **配置**：`application.yml` Flyway locations 加 `db/migration/ai`；加 `spring.ai.mcp.server.*`（SSE，name/version/type，为 B09 MCP Server 预备）。

### 3.2 Python 侧（backend/ai-service，新建）
- `pyproject.toml`：依赖 fastapi/uvicorn/python-dotenv/httpx/pydantic/qdrant-client/dashscope/langchain/langgraph/langchain-mcp-adapters/markitdown/numpy；dev 依赖 pytest/pytest-asyncio。**不装 torch**（embedding 走阿里）。
- `app/config.py`：`Settings.from_env()` 从 `.env` 读取，缺失必需项快速失败。
- `app/main.py`：FastAPI 入口，挂 health / runs / materials 三个路由。
- `app/api/`：`health.py`（健康检查）、`runs.py`（AI 任务入口契约占位，B09 实现）、`materials.py`（`/internal/materials/ingest`，内部令牌校验 + 解析入库 + 回调 Java 状态）。
- `app/rag/`：`chunker.py`（Markdown 结构感知分块，带 start/end/chapter/page、长段落滑窗 overlap）、`parser.py`（MarkItDown 转 Markdown + 路径穿越/扩展名/大小校验）、`embedder.py`（Embedder 端口 + DashScope 主实现 + TF-IDF 兜底 + FallbackEmbedder）、`store.py`（ChunkStore 端口 + Qdrant 适配器，course_id 过滤隔离）、`pipeline.py`（解析→分块→embedding→先删旧块再写新块）。
- `tests/`：health/契约 3 例 + chunker 4 例 + pipeline 3 例，**全 mock 外部依赖**，不依赖真实 key/Qdrant。

### 3.3 部署与配置
- `deploy/ai.Dockerfile`：Python 3.12-slim，非 root 运行，不装 torch。
- `deploy/docker-compose.yml`：新增 `qdrant`（v1.12.6，数据卷）与 `ai-service`（`env_file: ../backend/ai-service/.env` 注入，端口不映射宿主，healthcheck）。backend 补 `CO_INTERNAL_TOKEN` 与 ai-service 同源；加 `qdrant-data` 卷。
- `.gitignore`：新增 `.venv/`、`venv/`、`__pycache__/`、`*.pyc`、`.pytest_cache/`（连同既有的 `.env`，确保虚拟环境与密钥不入库）。
- `.env.example`：配置模板（键名+占位值，安全入库）；真实 `.env` 不入库。

## 4. API 变更
| 方法 | 路径 | 说明 | 鉴权 |
|---|---|---|---|
| POST | `/api/v1/courses/{courseId}/materials` | 注册资料版本（元数据） | authenticated + 应用层课程管理校验 |
| GET | `/api/v1/courses/{courseId}/materials` | 资料列表（分页） | authenticated + 课程成员 |
| GET | `/api/v1/materials/{id}` | 资料详情 | authenticated + 课程成员 |
| POST | `/api/v1/materials/{id}/publish` | 发布资料 | authenticated + 课程管理 |
| POST | `/api/v1/materials/{id}/disable` | 停用资料 | authenticated + 课程管理 |
| POST | `/api/internal/materials/{id}/ready` | Python 回调：解析成功置 READY | `X-Internal-Token` |
| POST | `/api/internal/materials/{id}/failed` | Python 回调：解析失败置 FAILED | `X-Internal-Token` |
| GET | `ai-service /health` | 服务健康 | 无 |
| POST | `ai-service /internal/materials/ingest` | Java 触发解析入库 | `X-Internal-Token` |
| POST | `ai-service /ai-runs` | AI 任务入口（B09 实现，P0 回执占位） | 内部 |

## 5. 数据库变更
- 迁移 `db/migration/ai/V202612020003__ai_b08_material.sql`（Flyway 全局版本号排序，接在 B07 的 `...0002` 后）：
  - `ai_material`：资料版本元数据 + 状态 + 上传人，逻辑外键（course_id / uploader_id），无物理外键。
  - `ai_chunk`：块元数据（material_id/course_id/chunk_index/content/chapter/page_no/start_offset/end_offset/token_count），`uk_ai_chunk_material_index` 幂等，`idx_ai_chunk_course` 支撑课程隔离检索。
- Qdrant collection `ai_chunks`：payload 带 `course_id`/`material_id`/`chapter`/`page_no`/偏移，检索按 `course_id` 过滤（命名空间隔离，防跨课程泄露）。
- 表名前缀 `ai_`：ArchUnit FF-6 的 `TABLE_PREFIX` 硬编码未含 ai（既有测试，本批不改断言），本批自愿按前缀约定命名。

## 6. 错误码
- `AI-4001` 资料字段非法（标题/类型/存储路径）、`AI-4002` 状态冲突、`AI-4003` 任务幂等键非法、`AI-4004` 任务状态非法推进、`AI-4005` 同名资料冲突（409）、`AI-4006` 资料不存在（404）、`AI-4007` 越权（403）。
- `AI-5xxx`（Python 侧）：解析失败、Qdrant 不可用、embedding 失败——结构化错误 JSON + 回调 Java 置 FAILED。

## 7. 设计决策
- **分层反转（用户拍板）**：Java 业务主脑持有状态真相源（资料状态机/AI 任务状态机/权限/事务），Python 是推理子脑。Python 不直接改业务状态，只经内部回调推进；守住「状态不被 LLM 非确定性污染」。
- **Spring AI 版本实测定案**：Boot 3.4.5 唯一兼容的是 Spring AI **1.0.0**（其 POM 精确依赖 `spring-boot-starter:3.4.5` + `mcp-spring-webmvc:0.10.0`/Spring 6.x）；1.1.x 需 Boot 3.5.7+、2.0.x 需 Boot 4.0（Spring 7.0.7）。用户拍板「不动 Boot 版本」，故 MCP 用 **SSE**（1.0.0 无 Streamable HTTP 类）。见 `.workbuddy/tasks/B08开发方案.md` D10/D11。
- **embedding 用阿里 DashScope text-embedding-v3（用户指定）**：免装 torch、环境轻；fallback 链「阿里 → 本地 bge-small-zh（可选） → TF-IDF」，key/网络故障时降级不瘫痪。
- **配置统一 .env（用户指定）**：key/路径/URL 全写 `backend/ai-service/.env`，Python 用 python-dotenv 读，Java/compose 用 env_file 注入；`.gitignore` 排除 `.env`，另建 `.env.example` 模板入库；不配系统全局变量。
- **借鉴 HelloAgents 第八章**：MarkItDown 统一转 Markdown、结构感知分块（带位置，满足引用定位）、嵌入 fallback 链、`course_id` 命名空间隔离。MQE/HyDE 后置，四层记忆系统不搬。
- **Python 重依赖延迟导入**：qdrant/dashscope/markitdown 在方法内导入，P0/P1 单测无需安装即可 mock，降低本地环境门槛。

## 8. 验证结果
- `mvn -B test`：**32 模块全 SUCCESS**（原 27 + co-ai 6），含 ArchUnit FF-1~FF-6；新增领域测试 11 例 + 应用测试 7 例。
- `co-ai-domain` 覆盖率门禁 0.70：JaCoCo check 因中文路径 `jacoco.exec` 未生成被跳过（项目既有现象，非本批引入），与现有模块行为一致。
- `pytest`：**10 例全绿**（health/契约 3 + chunker 4 + pipeline 3），全 mock 外部依赖。
- `mvn -B verify`（Docker）：Flyway 迁移成功应用（含新的 `ai_b08_material.sql`，日志见 FlywayExecutor 正常连库），Spring 上下文完整启动，co-ai 新 bean 无装配歧义。**Failsafe IT 4 例失败，全部为既有基线缺陷**（`CampusOverflowFlowIT` 2 例 409 = `QuestionJpaEntity.updatedAt` 未赋值；`PlatformFoundationsIT` 2 例 = 缺事务调 MANDATORY 方法），与 B06/B07 诊断一致，与 B08 改动无关；按方案 D9 类取舍本批不修。

## 9. 遗留事项
- **B09（下一批）**：召回生成——co-ai AI 任务状态机 + Spring AI MCP Server 工具（只读 `find_course_materials`/`load_chunk`/`find_endorsed_answers` + 唯一写入口 `submit_answer_draft`）；Python langgraph agent + MCP Client 编排检索→证据充分性判断→拒答/生成→引用校验；Java 终审 + 草稿落库；AI 不发奖励、草稿不进学生结果。
- 资料二进制真实存储（受控存储/共享卷）与上传端点：P1 仅登记元数据 + 占位路径，实际文件落盘/下载待补。
- 真 LLM 接入（D4 当前无生成，B09 再定）；SSE 传输在 B09 可评估随 Boot 升级切 Streamable。
- 4 个既有 IT 基线缺陷待另批修复；CI `SPRINT_MODULES` 推进 S3 需走 PR（`.github/workflows/ci.yml` 不在 backend/）。
