# 1　项目概述

## 1.1　产品愿景

CampusOverflow 面向校内课程学习场景，将分散在群聊、私聊和口头答疑中的课程问题，沉淀为按课程、标签和知识点组织的可检索问答社区。平台不仅关注“提出问题—得到答案”，还通过采纳、声誉积分、课程资料、AI 参考和教师审核形成闭环，使优质回答能够被后续学生持续复用。

与传统的即时通讯答疑相比，CampusOverflow 的优势体现在三个方面：一是课程问题有明确归属，便于按课程和标签聚合；二是回答质量可通过采纳、投票和来源引用进行治理；三是 AI 参考生成与课程资料库结合，为学生提供带出处的学习辅助，同时保留教师最终审核权。

## 1.2　目标用户与使用场景

平台用户分为学生、教师、助教和管理员四类。学生既可能提问，也可能回答他人问题；教师与助教负责课程资料、AI 草稿和举报治理；管理员负责账号、角色和全局审计。表 1-1 给出了主要角色与典型场景。

**表 1-1　用户角色与典型使用场景**

| 用户角色 | 描述 | 典型使用场景 |
|---|---|---|
| 学生（提问者） | 在课程内发布问题、补充信息、采纳答案、发起 AI 参考 | 学习 ReAct、RAG、上下文工程等知识点时提出问题；对满意的答案执行采纳；资料不足时查看 AI 参考的引用章节 |
| 学生（回答者） | 回答问题、参与投票、维护个人声誉 | 基于课程资料和自身理解回答问题；通过被采纳、被赞同获得声誉与积分 |
| 教师 / 助教 | 管理课程、上传和发布资料、审核 AI 草稿、处理举报 | 上传 Markdown/Word 资料；审核 AI 参考的来源与正文；发布后形成正式回答；对问题合并和来源失效进行复核 |
| 管理员 | 管理用户角色、查询审计记录、处理全局治理事件 | 调整用户角色；审计角色变更；查看举报管理和规则版本；排查跨上下文一致性异常 |

核心使用场景可以概括为“课程沉淀问答 + 资料驱动 AI + 教师审核治理”。学生的问题不仅得到一次回答，还会成为课程知识库的一部分；教师上传的资料经过解析、分块、向量化后进入 RAG 检索范围；AI 生成的参考必须携带来源，并在教师审核后发布，避免模型输出直接成为权威结论。

## 1.3　功能完成情况

项目任务书规定的必做模块均已实现，选做模块在现有交付范围内完成了课程资料、RAG、AI 参考、审核队列、困惑点、周报、审计、举报与问题合并等扩展能力。表 1-2 按模块汇总完成情况。

**表 1-2　功能模块完成情况**

| 功能模块 | 类型 | 状态 | 负责人 | 对应用户故事 |
|---|---|---|---|---|
| 用户注册与登录（初始版本） | 已提供 | 已复用并扩展 | 秦子涵 | US-02 |
| 课程、成员与角色权限 | 必做 / 基础 | 完成 | 秦子涵 | US-02、US-03 |
| 问题发布、编辑、删除与状态机 | 必做 | 完成 | 罗宇昊 | US-01 |
| 回答、评论与来源标记 | 必做 | 完成 | 罗宇昊 | US-04 |
| 标签、分类浏览与搜索 | 必做 | 完成 | 罗宇昊 | US-01、US-10 |
| 投票与采纳答案 | 必做 | 完成 | 罗宇昊 | US-05、US-06 |
| 声望、积分与撤销冲正 | 必做 | 完成 | 罗宇昊 | US-08 |
| 个人主页与通知 | 必做 | 完成 | 罗宇昊 | US-10 |
| 悬赏与课程预算 | 选做 | 完成 | 罗宇昊 | US-09 |
| 课程资料上传、解析、发布与版本失效 | 选做 | 完成 | 罗宇昊 | US-11 |
| RAG 检索与 AI 参考生成 | 选做 | 完成 | 罗宇昊 | US-12 |
| AI 草稿、教师审核与来源治理 | 选做 | 完成 | 罗宇昊 | US-13 |
| 困惑点、课程周报与重复问题候选 | 选做 | 完成 | 罗宇昊 | US-14 |
| 审计、举报管理与问题合并 | 选做 | 完成 | 罗宇昊 | US-14 |

# 2　团队组织与开发过程

## 2.1　角色分工

项目采用 Scrum 与 GitHub Flow 相结合的协作方式。每个 Sprint 计划会明确目标、故事清单和验收标准；开发过程中通过短生命周期功能分支和 Pull Request 集成；Sprint 评审展示可运行软件，回顾会形成改进行动。GitHub 账号与职责口径与 D3 敏捷过程证据包保持一致。团队成员共 4 人：秦子涵（学号 2024117133，GitHub：Jianyanya，产品负责人）、曾德崴（学号 2024117125，GitHub：Loveyilisi，Scrum Master）、罗宇昊（学号 2024117131，GitHub：lyh0831-hub，AI / 后端）、陆子皓（学号 2024117170，GitHub：Ra1ntrail，前端）。

**表 2-1　各 Sprint 角色分工**

| Sprint | 产品负责人（PO） | Scrum Master | 开发者 |
|---|---|---|---|
| Sprint 1 | Jianyanya | Loveyilisi | lyh0831-hub（AI / 后端）、Ra1ntrail（前端）、Jianyanya（身份 / 课程）、Loveyilisi（CI） |
| Sprint 2 | Jianyanya | Loveyilisi | lyh0831-hub（AI / 后端）、Ra1ntrail（前端）、Loveyilisi（CI） |
| Sprint 3 | Jianyanya | Loveyilisi | lyh0831-hub（AI / 后端）、Ra1ntrail（前端）、Loveyilisi（CI） |
| Sprint 4 | Jianyanya | Loveyilisi | lyh0831-hub（AI / 后端）、Ra1ntrail（前端）、Loveyilisi（CI） |

AI 与后端在项目管理和报告中合并为同一技术模块群：Java 后端承担业务规则、任务编排、鉴权和事务；Python AI 服务承担文档解析、向量检索和模型推理。两者通过内部 HTTP/MCP 契约协作，不因报告分组而改变实际进程边界。

## 2.2　迭代总览

项目依次完成平台基础、问答与声誉、RAG 与 AI 参考、治理与收口四个阶段。表 2-2 的故事点、日期和完成率统一取自 D3 敏捷过程证据包；D3 已注明其燃尽图为依据仓库交付记录整理的自绘图（含各 Sprint 理想线与实际线），不作为 GitHub Projects 平台导出图表述。

**表 2-2　迭代总览**

| Sprint | 起止日期 | Sprint 目标 | 计划故事点 | 完成故事点 | 完成率 |
|---|---|---|---:|---:|---:|
| Sprint 1 | 2026-11-04 至 2026-11-25 | 打通身份—课程—人工问答闭环，建立渐进式质量门禁 | 43 | 43 | 100% |
| Sprint 2 | 2026-11-26 至 2026-12-03 | 补齐声誉积分、悬赏、搜索、通知与排行榜 | 29 | 29 | 100% |
| Sprint 3 | 2026-12-03 至 2026-12-09 | 建成课程资料 RAG、AI 参考与教师审核闭环 | 39 | 39 | 100% |
| Sprint 4 | 2026-12-09 至 2026-12-15 | 补齐困惑点、周报、重复问题合并、管理治理与质量收口 | 13 | 13 | 100% |
| 合计 | — | — | 124 | 124 | 100% |

图 2-1 使用 D3 证据包中的燃尽总览图。当前可确认的里程碑包括：S3 全量质量门禁于 2026-12-03 收口；B14-2 于 2026-12-10 完成失败可重试与任务悬挂治理；最新一批完成 AI 生成额度计费和教师资料上传。

**图 2-1　各 Sprint 燃尽总览**

> 数据来源：`docs/defense/D3-agile/burndown/burndown-overview.png`。该图为 D3 依据仓库交付记录整理的自绘燃尽总览图；每个 Sprint 另有单张燃尽图 `burndown-sprint-1.png` 至 `burndown-sprint-4.png`，均含理想线与实际线。

## 2.3　过程改进

回顾会形成的两项重要改进行动已落实：一是把架构约束从口头约定转为 ArchUnit 适应度函数；二是把 CI 从“允许失败”逐步收紧为全量硬门禁。表 2-3 说明问题、行动和效果。

**表 2-3　回顾会改进行动及落实情况**

| 序号 | 发现的问题 | 改进行动 | 落实 Sprint | 效果 |
|---|---|---|---|---|
| 1 | 跨上下文依赖容易随开发演变为反向依赖 | 引入 ArchUnit，禁止跨上下文直接依赖 application/domain/infrastructure | Sprint 1—S4 | FF-1～FF-6 全量测试通过，分层破坏在 CI 中可直接拦截 |
| 2 | 起始代码存在大量 TODO，早期全量 CI 长期红灯 | 按 ADR-009 实施 S0—S3 渐进门禁，S3 恢复全量 | Sprint 1—S4 | 2026-12-03 起全量单测、覆盖率和集成测试成为硬门禁；未使用忽略失败或删除测试的方式 |
| 3 | AI 失败后任务可能停在 RUNNING | 将组件构造纳入异常兜底，失败统一回写 FAILED，并提供前端重试 | Sprint 4 | 真机验证任务可由 RUNNING 进入 SUCCEEDED；失败不再无限悬挂 |
| 4 | 资料上传入口隐蔽 | 在“我的课程”和教师工作台增加直达入口 | Sprint 4 | 教师可直接进入课程资料页上传 Markdown/Word |

# 3　需求分析

## 3.1　用户故事地图

用户故事围绕“提问—回答—采纳—沉淀”的主活动展开，RAG、AI 参考、教师审核和治理能力作为纵向发布层级逐步叠加。图 3-1 展示了主活动与各阶段能力之间的关系。

![图 3-1　用户故事地图](D:/软件工程/cs2411-team08-campus-overflow/docs/defense/D2-项目总结报告/assets/story-map.png)

用户故事地图的横轴是用户从发现问题到知识沉淀的活动流，纵轴是迭代发布优先级。Sprint 1 先保证账号、课程和问答主流程可用；Sprint 2 补齐投票、采纳、声誉和发现能力；Sprint 3 引入课程资料与 AI 参考；Sprint 4 完成治理、审计和可靠性收口。该划分使每个 Sprint 都能形成可演示的垂直切片，而不是长期只交付基础设施。

## 3.2　核心用户故事与验收标准

表 3-1 与 D3 产品待办列表采用同一套用户故事编号、优先级和故事点，避免不同答辩材料之间出现编号错位。验收标准采用 Given-When-Then 表达，覆盖正常路径、权限边界和失败恢复。

**表 3-1　核心用户故事与验收标准**

| 编号 | 用户故事 | 验收标准（Given-When-Then） | 优先级 | 故事点 |
|---|---|---|---|---:|
| US-01 | 作为学生，我想发布带标签的问题，以便同学按主题找到它 | Given 已登录且为课程成员；When 提交标题、正文和 1–5 个标签；Then 问题出现在最新列表首位，标签可点击筛选 | Must | 5 |
| US-02 | 作为学生，我想注册登录并选择课程，以便进入对应领域提问 | Given 未登录；When 用学号密码登录并选择已加入课程；Then 建立学生身份进入课程，越权课程被拒 | Must | 8 |
| US-03 | 作为教师，我想创建课程并管理成员与助教，以便组织教学 | Given 教师身份；When 创建课程并任命助教；Then 课程生效且助教获授权，不能替换所有者或授予平台管理员 | Must | 8 |
| US-04 | 作为课程成员，我想回答问题并发表评论，以便互助与澄清 | Given 有权访问问题；When 提交回答或评论；Then 内容按关联展示、来源记为人工，刷新不丢草稿 | Must | 8 |
| US-05 | 作为用户，我想对答案赞踩或撤票，以便表达质量判断 | Given 非本人答案；When 投 +1/−1 或撤票；Then 每人每对象仅一票，重复同值不重复计分 | Must | 3 |
| US-06 | 作为提问者，我想采纳一个答案，以便告诉后来者哪个方案有效 | Given 我是提问者且问题未采纳；When 点击“采纳”；Then 该答案置顶并标记，回答者声望增加 | Must | 3 |
| US-07 | 作为教师，我想认证正确答案并复核撤销错误采纳，以便保证权威性 | Given 课程教师或助教；When 认证答案或填写理由复核错误采纳；Then 打认证标记、答主积分 +5，撤销时冲正并留痕 | Must | 8 |
| US-08 | 作为用户，我想查看声誉积分流水与排行榜，以便了解贡献 | Given 本人或公开主页；When 查看流水或榜单；Then 显示余额与冲正记录，私有账目仅本人可见 | Should | 8 |
| US-09 | 作为学生或教师，我想发布悬赏并在采纳或到期时结算退款，以便激励答题 | Given 合格问题且余额足够；When 发布悬赏并触发结算或到期；Then 冻结、发放、退款金额守恒，并发仅一次终态 | Should | 13 |
| US-10 | 作为用户，我想搜索问题并查看通知，以便发现内容与跟进互动 | Given 本人身份与课程权限；When 按条件搜索或查看通知；Then 仅返回有权内容、服务端分页过滤，通知可标记已读 | Should | 8 |
| US-11 | 作为教师，我想上传发布课程资料并管理版本，以便 AI 依据课程内容回答 | Given 授权教师；When 上传文本/MD/PDF 并发布或停用；Then 解析分块入索引，未发布或停用不被检索，新版本发布前保留旧版 | Should | 13 |
| US-12 | 作为学生，我想看带引用的 AI 参考与相似问题，依据不足时转人工 | Given 有权课程且有足够证据；When 生成 AI 参考或请求相似推荐；Then 返回带有效引用的答案且不发奖励，证据不足则拒答并进教师队列 | Should | 13 |
| US-13 | 作为教师，我想处理审核队列、发布草稿并处置举报，以便把好质量关 | Given 有拒答、超时或举报任务；When 领取并发布草稿或处理举报；Then 保留 AI 来源、同事务发布，重复提交不产生双答案 | Should | 13 |
| US-14 | 作为教师或管理员，我想查看困惑点周报、合并重复问题并管理后台，以便治理平台 | Given 教师或管理员；When 查看周报、确认合并或配置规则角色；Then 统计可追溯、合并不重发奖励，管理操作留痕 | Could | 13 |
| US-15 | 作为平台，我想评估学习排序、统一认证、实物兑换与实时推送，以便后续增强 | Given 真实标注与对接条件成熟；When 评估上述能力；Then 通过评测或对接验证后再排期，不阻塞首版 | Won't | — |

## 3.3　非功能需求

非功能需求尽量采用可度量指标。性能指标已通过 2026-12-15 本地 50 并发压测测得 P95 与吞吐量，记录见 D4 测试报告及 D4-coverage/performance/；本轮仅覆盖本地小数据集下的核心列表读接口，不将其扩大为生产容量结论。表 3-2 给出指标与验证方法。

**表 3-2　非功能需求**

| 编号 | 类别 | 需求描述 | 度量指标 | 验证方法 |
|---|---|---|---|---|
| NFR-01 | 性能 | 常规课程问答操作保持低延迟 | 目标：50 并发时核心列表接口 P95 < 500 ms；实测 48.62 ms（2026-12-15 本地 50 并发 60 s，0 错误） | 并发负载脚本压测并归档 D4 |
| NFR-02 | 安全 | 认证、授权、CSRF 与输入安全形成统一防护 | 未登录受保护接口返回 401；越权返回 403；上传仅允许白名单格式 | 安全单测、集成测试与人工越权用例 |
| NFR-03 | 可用性 | AI 失败可恢复，资料上传有明确状态 | 失败任务进入 FAILED；前端可重试；上传文件 ≤ 20 MB | AiRunServiceTest、真机失败注入与上传联调 |
| NFR-04 | 可维护性 | 限界上下文边界与依赖方向可自动验证 | ArchUnit FF-1～FF-6 全量通过 | `mvn test` 与 CI |
| NFR-05 | 一致性 | 声誉和积分变动可追溯、可幂等 | 余额等于流水汇总；重复事件不重复记账 | 账本唯一键、对账任务与集成测试 |
| NFR-06 | 可追溯性 | AI 参考能定位到资料与版本 | 引用包含 materialId、versionNo、chunkId 与失效状态 | AI 来源测试与教师审核台人工核对 |
| NFR-07 | 可构建性 | 干净环境可按文档完成构建 | Java、Python、前端类型检查与构建均通过 | CI 与本地验证记录 |

# 4　系统设计

## 4.1　总体架构

CampusOverflow 采用模块化单体架构。后端以 Spring Boot 3.4.5 和 Java 21 实现，按 Identity、Q&A、Reputation、Discovery、AI 四个限界上下文拆分，各上下文内部遵循 domain、application、infrastructure、interfaces 分层。前端使用 React 18、TypeScript 和 Vite。AI 与后端合并为同一技术模块群，但运行时由 Java 后端与 Python FastAPI 服务协作完成推理。图 4-1 给出总体结构。

![图 4-1　系统总体架构](D:/软件工程/cs2411-team08-campus-overflow/docs/defense/D2-项目总结报告/assets/architecture.png)

架构的主要特点是“逻辑分上下文、物理先单体”。模块化单体降低了课程项目的部署与事务复杂度，又通过发布语言、六边形架构和 ArchUnit 保留未来拆分为微服务的空间。跨上下文调用只允许依赖对方 `api` 包，不允许直接访问对方 application、domain、infrastructure 或 interfaces。

**表 4-1　技术选型**

| 层次 | 技术 | 版本 | 选型理由 |
|---|---|---|---|
| 前端 | React、TypeScript、Vite、React Router | React 18.3、TS 5.5、Vite 5.4 | 类型安全、开发反馈快、社区成熟；Markdown 渲染用于问题正文与 AI 参考 |
| 后端 | Java、Spring Boot、Spring Security、Spring Data JPA | Java 21、Boot 3.4.5 | 事务、安全、数据访问生态完善，适合模块化单体 |
| AI / 后端 | Python、FastAPI、markitdown、DashScope、Qdrant Client | 以锁定环境为准 | 文档解析与模型生态成熟；通过内部 HTTP/MCP 与 Java 协作 |
| 数据库 | MySQL、Redis | MySQL 8、Redis 7 | 关系数据承载业务事实；Redis 提供会话、限流与缓存能力 |
| 图数据库 | Neo4j | 5.x | 探索课程、标签与知识点的关系查询 |
| 测试 | JUnit、Testcontainers、pytest、TypeScript 类型检查 | 以 POM/锁文件为准 | 覆盖领域规则、真实中间件集成、Python 检索与前端构建 |
| 构建与部署 | Maven、npm、Docker、GitHub Actions | CI 配置所见版本 | 统一构建入口，自动执行编译、测试、覆盖率与镜像构建 |

## 4.2　与初始版本的集成

项目在教师提供的用户注册与登录模块上扩展，保留原有认证入口和数据表语义，同时将用户、课程、成员和角色统一到 Identity 限界上下文。表 4-2 说明复用方式与回归验证。

**表 4-2　初始版本组件的复用与修改**

| 初始版本组件 | 复用方式 | 本团队的修改 | 回归验证 |
|---|---|---|---|
| 用户实体与数据表 | 扩展 | 增加角色、状态和个人资料相关字段，保持 user_id 作为稳定标识 | Identity 领域单测与集成测试 |
| 注册与登录接口 | 扩展 | 保留 `/api/v1/auth/login` 与 CSRF 流程，补充统一错误码和会话处理 | 登录、未登录访问、CSRF 用例 |
| 认证与鉴权机制 | 扩展 | 增加课程成员角色、教师管理权限和内部服务令牌校验 | InternalAuthFilterTest、越权接口测试 |
| 原有测试用例 | 直接复用 | 不删除、不跳过；新行为通过新增测试覆盖 | 全量 `mvn test` 通过 |

## 4.3　领域模型与数据库设计

核心数据表围绕用户、课程、问题、回答、投票、声誉账本、资料、AI 任务、草稿、审核任务、通知、审计和 Outbox 组织。图 4-2 给出逻辑 ER 图，实际数据库包含 43 张表，覆盖治理、规则版本、课程周报和搜索投影等细节。

![图 4-2　数据库 ER 图](D:/软件工程/cs2411-team08-campus-overflow/docs/defense/D2-项目总结报告/assets/diagram-0.png)

**表 4-3　核心数据表**

| 表名 | 说明 | 主要字段 | 索引与约束 |
|---|---|---|---|
| user | 用户 | user_id、username、password_hash、role、status | username 唯一；角色与状态枚举约束 |
| course / course_member | 课程与成员 | course_id、code、user_id、member_role | course code 唯一；(course_id,user_id) 唯一 |
| question | 问题 | question_id、course_id、author_id、title、body、status、version | 课程、作者、状态与标签关联索引 |
| answer | 回答 | answer_id、question_id、author_id、source、accepted | question_id 索引；来源枚举约束 |
| vote | 投票记录 | id、answer_id、user_id、value | (answer_id,user_id) 唯一，防止重复投票 |
| rep_account / rep_ledger | 声誉账户与只追加账本 | user_id、reputation、points；event_id、reason、delta | (event_id,user_id,reason) 唯一 |
| material | 课程资料与版本 | material_id、course_id、title、version_no、status、source_hash | (material_id,version_no) 唯一；课程索引 |
| ai_run | AI 任务 | run_id、question_id、requester_id、status、idempotency_key、cost | idempotency_key 唯一；问题与请求者索引 |
| answer_draft / review_task | AI 草稿与审核任务 | draft_id、run_id、source_refs；task_id、status、assignee | run_id 唯一；审核状态索引 |
| outbox_event / processed_event | 事务发件箱与消费记录 | event_id、type、payload、status；consumer、event_id | event_id 唯一；消费幂等约束 |
| notification / audit_event | 通知与审计 | user_id、read_at、type；actor、action、target、rule_version | 用户未读索引；审计时间索引 |

## 4.4　接口设计

后端遵循 RESTful 风格，业务接口统一使用 `/api/v1` 前缀。请求认证基于会话，非 GET 请求需要 CSRF 令牌；内部 AI 回调使用 `X-Internal-Token`。统一响应采用 `code/message/data` 结构，错误码同时映射 HTTP 状态码。Swagger 地址为 `http://localhost:8080/swagger-ui.html`。

统一响应格式示例：

```json
{
  "code": 0,
  "message": "ok",
  "data": {}
}
```

**表 4-4　错误码**

| 错误码 | HTTP 状态码 | 含义 | 典型场景 |
|---|---:|---|---|
| 0 | 200 | 成功 | 查询、发布、审核成功 |
| REP-1002 | 409 | 可用积分不足 | 第 4 次起生成 AI 参考但余额不足 |
| AI-4003 | 403 | 无课程访问权限 | 非课程成员发起 AI 生成 |
| AI-4008 | 409 | 幂等或任务状态冲突 | 重复提交同一幂等键；历史版本兼容场景 |
| AI-4015 | 400 | 资料文件为空 | 上传空文件 |
| AUTH-401 | 401 | 未登录或会话失效 | 未登录访问受保护接口 |
| FORBIDDEN | 403 | 无权执行操作 | 学生调用教师资料上传接口 |
| VALIDATION | 400 | 参数校验失败 | 标题为空、分页参数非法 |
| NOT_FOUND | 404 | 资源不存在 | 问题、课程或资料不存在 |
| INTERNAL | 500 | 服务器内部错误 | 未预期异常 |

**表 4-5　核心接口清单**

| 方法 | 路径 | 说明 | 是否需要登录 |
|---|---|---|---|
| POST | `/api/v1/auth/login` | 用户登录 | 否（需要 CSRF） |
| GET | `/api/v1/auth/csrf` | 获取 CSRF 令牌 | 否 |
| GET | `/api/v1/courses` | 我的课程 | 是 |
| POST | `/api/v1/courses/{courseId}/join` | 加入课程 | 是 |
| GET | `/api/v1/courses/{courseId}/questions` | 课程问题列表 | 是 |
| POST | `/api/v1/questions` | 发布问题 | 是 |
| POST | `/api/v1/questions/{questionId}/answers` | 回答问题 | 是 |
| POST | `/api/v1/questions/{questionId}/accepted-answer` | 采纳答案 | 是 |
| POST | `/api/v1/questions/{questionId}/ai-runs` | 发起 AI 参考 | 是 |
| GET | `/api/v1/questions/{questionId}/ai-runs/quota` | 查询 AI 额度与余额 | 是 |
| POST | `/api/v1/courses/{courseId}/materials/upload` | 上传 Markdown/Word 资料 | 是（教师权限） |
| POST | `/api/v1/materials/{materialId}/publish` | 发布资料版本 | 是（教师权限） |
| GET | `/api/v1/courses/{courseId}/review-tasks` | 教师审核队列 | 是（教师权限） |

## 4.5　关键流程时序图

采纳答案和 AI 参考生成是两条关键链路。采纳答案通过事务性 Outbox 将声誉、通知和搜索投影解耦；AI 参考生成通过 Java 任务编排与 Python 推理协作，并在教师审核后发布。图 4-3 和图 4-4 分别给出时序。

![图 4-3　采纳答案时序图](D:/软件工程/cs2411-team08-campus-overflow/docs/defense/D2-项目总结报告/assets/diagram-1.png)

![图 4-4　AI 参考生成与教师审核时序图](D:/软件工程/cs2411-team08-campus-overflow/docs/defense/D2-项目总结报告/assets/diagram-2.png)

采纳流程中，问题状态更新与 Outbox 事件在同一个本地事务提交，避免“业务成功但事件丢失”。AI 流程中，额度判断与积分扣费发生在任务创建之前，扣费与 AI 任务记录依赖同一事务回滚；Python 初始化失败会回写 FAILED，用户可以重新生成。最新计费规则按 `(questionId, requesterId)` 跨问题版本累计，前 3 次免费，第 4 次起每次 5 积分。

## 4.6　架构决策记录（ADR）

项目共维护多条 ADR，本章选取两条最能代表系统特征的决策：事务性发件箱和只追加声誉账本。另有“渐进式质量门禁”“低代码平台选型”“灰度与持久化隔离”等记录，完整内容见 `docs/adr/`。

**表 4-6　ADR-001：跨上下文集成使用事务性发件箱**

| 标题 | 跨上下文集成使用事务性发件箱 |
|---|---|
| 状态 | 已采纳 |
| 日期 | 2026-10-27 |
| 背景 | 采纳回答会触发声誉、徽章、悬赏、搜索投影和通知；同步调用放大耦合，普通异步事件可能在事务回滚后丢失 |
| 备选方案 | 同步调用下游；AFTER_COMMIT 事件；直接使用消息队列 |
| 决定 | 业务写入与 outbox_event 同事务；OutboxRelay 使用 `FOR UPDATE SKIP LOCKED` 和租约投递；至少一次语义，消费端幂等 |
| 后果 | 消除业务成功但事件丢失；下游故障不阻塞主流程；代价是最终一致、需要处理积压与死信 |

**表 4-7　ADR-002：声誉采用只追加账本与定期对账**

| 标题 | 声誉采用只追加账本与定期对账 |
|---|---|
| 状态 | 已采纳 |
| 日期 | 2026-10-27 |
| 背景 | 直接更新用户声望无法解释来源，重复事件会导致重复加分，异常后难以修复 |
| 备选方案 | 只存汇总值；每次实时聚合账本；事件溯源完整实现 |
| 决定 | 所有变动写入 rep_ledger，rep_account 作为派生汇总；唯一键保证幂等；每日对账暴露不一致 |
| 后果 | 每次加减分可追溯、可重放、可解释；代价是写放大和账本持续增长，需要按学期归档 |

# 5　实现说明

## 5.1　代码结构与分层

后端不是单层 Controller-Service 堆叠，而是按限界上下文和六边形架构组织。每个上下文包含 api、domain、application、infrastructure、interfaces 等模块；依赖方向由外层指向领域核心，ArchUnit 对反向依赖进行自动检查。前端采用 pages、components、api、types 等目录组织。

```text
backend/
  co-shared-kernel/       共享值对象、基础异常、通用契约
  co-identity/            用户、课程、成员、角色
    co-identity-api/      跨上下文发布语言
    co-identity-domain/   实体与领域规则
    co-identity-application/
    co-identity-infrastructure/
    co-identity-interfaces/
  co-qa/                  问题、回答、投票、采纳
  co-reputation/          声望、积分、账本、悬赏
  co-discovery/           标签、搜索、通知、排行榜
  co-ai/                  资料、AI 任务、草稿、审核
  co-bootstrap/           启动、安全、全局配置、ArchUnit
  ai-service/             Python FastAPI、RAG、MCP、推理
frontend/src/
  pages/                  页面与业务流程
  components/             通用展示组件
  api.ts                  REST 与 multipart 封装
  types.ts                前后端契约类型
  App.tsx                 路由与导航
```

**表 5-1　分层职责**

| 层 | 包或目录 | 职责 |
|---|---|---|
| 表示层 | `co-*-interfaces`、`frontend/src/pages` | 接收请求、参数校验、鉴权声明、统一响应与页面交互 |
| 业务层 | `co-*-application` | 用例编排、事务边界、跨上下文 api 调用、任务派发 |
| 领域层 | `co-*-domain` | 实体、值对象、状态机、领域事件与不变式 |
| 数据访问层 | `co-*-infrastructure` | JPA、Redis、HTTP、MCP、Python 存储适配器 |
| AI 服务 | `backend/ai-service/app` | 文档解析、分块、向量检索、模型推理、内部回调 |
| 前端 | `frontend/src` | 路由、状态展示、表单、上传、CSRF 与错误提示 |

## 5.2　关键实现

### 5.2.1　安全

安全设计覆盖认证、授权、CSRF、文件上传和内容渲染。问答正文在后端进行 Markdown 解析与 HTML 净化，前端列表摘要和高亮采用纯文本渲染，避免存储型 XSS。教师资料上传先校验课程管理权限，再校验文件大小与后缀，Python 以 UUID 文件名写入受控目录，避免路径穿越。

**表 5-2　安全风险与对策**

| 风险 | 对策 | 实现位置 | 验证测试 |
|---|---|---|---|
| XSS（问答正文与高亮） | CommonMark 解析 + OWASP Java HTML Sanitizer；列表纯文本渲染 | Q&A infrastructure、前端列表页 | 安全渲染守卫、内容净化单测 |
| SQL 注入 | Spring Data JPA 参数化查询，不使用字符串拼接 SQL | 各 infrastructure 模块 | 集成测试与代码评审 |
| 越权访问 | 课程成员角色 + 教师管理权限 + 管理员权限校验 | Identity api、各 application 用例 | 角色与权限测试、人工越权验证 |
| 密码存储 | BCrypt 哈希，不明文保存密码 | Spring Security 配置 | 认证测试 |
| 输入校验 | Bean Validation、枚举约束、分页与长度限制 | interfaces 层 | 参数校验测试 |
| CSRF | Cookie 令牌与 `X-XSRF-TOKEN` 请求头联动 | Spring Security、前端 api.ts | 登录与写操作联调 |
| 恶意文件上传 | 后缀白名单、20 MB 上限、UUID 文件名、内部令牌 | MaterialUploadService、Python materials API | 上传格式与权限测试 |

### 5.2.2　性能

性能措施包括列表分页、常用过滤字段索引、Redis 缓存、Qdrant payload 索引按进程只确保一次、Qdrant 超时设置为 30 秒，以及前端构建产物体积预算。表 5-3 给出措施与验证状态。2026-12-15 对核心问题列表接口执行 50 并发、60 秒本地压测：共 103,307 次请求、0 错误，P95 为 48.62 ms、P99 为 69.31 ms，达到 NFR-01 目标；数据与脚本归档于 `D4-coverage/performance/`。本轮未做移除索引或缓存前后的对照实验，且数据集只有 12 条问题，因此不报告优化加速比，也不将其表述为生产容量结论。

**表 5-3　性能优化措施与验证状态**

| 措施 | 解决问题 | 实现位置 | 验证状态 |
|---|---|---|---|
| 分页与索引 | 避免全表扫描和超大响应 | JPA 查询、Flyway 索引 | 集成测试通过；50 并发本地压测 P95 48.62 ms（未做索引前后对照） |
| Redis 缓存 | 降低热点查询与限流组件压力 | infrastructure 适配器 | 本地连通性通过 |
| Qdrant 索引缓存 | 避免每次 AI run 重复创建 payload 索引 | `QdrantChunkStore._index_ready` | Python 测试通过 |
| Qdrant 30 秒超时 | 降低跨境网络抖动导致的任务悬挂 | `QdrantClient(timeout=30)` | 真机任务可进入终态 |
| 前端体积预算 | 防止误引重依赖 | CI JS 产物 ≤ 1.5 MB | CI 配置已生效 |
| Outbox 批量认领 | 平衡事件延迟与数据库压力 | OutboxRelay | 集成测试通过 |

### 5.2.3　AI 参考与资料发布

资料上传是“AI 与后端”模块群的核心链路。教师上传 `.md/.markdown/.doc/.docx` 文件后，Java 完成权限与元数据校验，Python 完成受控存储和 SHA-256 计算，随后注册资料版本并派发解析。解析状态从 UPLOADED/PROCESSING 进入 READY，教师发布后资料进入 RAG 检索范围。资料停用或版本失效时，相关引用会同步失效，避免 AI 继续引用过期内容。

AI 生成规则已从“禁止重复生成”调整为额度计费：同一问题对同一用户跨版本累计，前 3 次免费，第 4 次起每次 5 积分。扣费通过 Reputation 发布接口完成，`commandId = ai-gen:<idempotencyKey>` 保证幂等；余额不足返回 `REP-1002`，不创建任务。生成结果以草稿形式进入教师审核队列，审核发布后才成为正式回答。

## 5.3　代码质量

代码质量由架构测试、类型检查、静态检查和评审共同保障。当前可确认 ArchUnit、Java 编译测试、前端 typecheck/build 和 Python pytest 均通过。经检查仓库与 CI 配置，项目未配置 Checkstyle、ESLint 和 Sonar，因此不存在告警统计；表 5-4 如实记为“未配置”，不写成 0 告警。

**表 5-4　静态检查结果**

| 工具 | 检查范围 | 严重 / 一般告警数 | 说明 |
|---|---|---|---|
| ArchUnit | 后端模块依赖 | 0（架构测试通过） | FF-1～FF-6 作为全量单测执行 |
| TypeScript | 前端 | 0（typecheck 通过） | CI 与本地构建均执行 |
| Checkstyle | 后端 | 未配置 | 后端 POM 与 CI 未配置 Checkstyle 插件 |
| ESLint | 前端 | 未配置 | package.json 无 lint 脚本与 eslint 依赖 |
| SonarLint / SonarQube | 全部代码 | 未配置 | 仓库无 Sonar 配置与扫描报告 |

# 6　测试摘要

## 6.1　测试概况

项目测试分为领域单元测试、真实中间件集成测试、Python AI 测试和前端构建检查。2026-12-15 本地实跑结果为：Java 单元测试与架构约束 476 条全部通过，后端集成测试 38 条全部通过，Python AI 测试 17 条全部通过，前端类型检查与生产构建通过；前端当前未提供独立单测脚本。行覆盖率门禁针对四个领域模块，阈值为 70%。表 6-1 汇总测试层次与结果。

**表 6-1　测试概况**

| 层次 | 工具 | 用例数 | 通过率 | 行覆盖率 | 分支覆盖率 |
|---|---|---:|---:|---:|---:|
| 后端单元测试 | JUnit 5、AssertJ | 476 | 100% | identity 86.0%<br>qa 83.9%<br>reputation 90.7%<br>discovery 78.8%<br>ai 83.1%<br>（2026-12-15 重生成） | identity 69.8%<br>qa 82.3%<br>reputation 91.0%<br>discovery 71.8%<br>ai 63.5% |
| 后端集成测试 | Spring Boot Test、Testcontainers | 38 | 100%（2026-12-15 复跑） | — | — |
| Python AI 测试 | pytest | 17 | 100% | 未采集 | 未采集 |
| 前端检查 | TypeScript、Vite | 类型检查 / 构建 | 100% | — | — |
| 架构约束 | ArchUnit | 包含于后端单测 | 100% | — | — |

覆盖率只统计团队新增或修改的领域代码，排除 DTO、配置类、启动类和纯适配器代码；具体排除规则以 JaCoCo 配置为准。完整用例、覆盖率 HTML 和失败重跑记录见 D4 测试报告。

## 6.2　缺陷统计

项目开发中修复了多个具有代表性的缺陷，包括 AI 任务停在 RUNNING、Qdrant 索引重复创建导致超时、上传响应字段命名不一致、积分扣费服务缺少公开委托方法、资料上传权限校验晚于文件落盘等。由于团队未建立独立 Issue 缺陷台账，表 6-2 的数量按 D4 测试报告与开发记录中已归档的缺陷统计，仅反映已归档记录，不代表全部测试发现；定稿时再关联真实 Issue 编号。

**表 6-2　缺陷统计**

| 严重级别 | 发现数 | 已修复 | 遗留 | 典型缺陷 |
|---|---:|---:|---:|---|
| 致命 | 0 | 0 | 0 | 无已知未修复致命缺陷 |
| 严重 | 3 | 3 | 0 | 已修复：Java 侧 RUNNING 超时看门狗、AI 初始化异常未回写终态、重复生成限制不合理 |
| 一般 | 6 | 4 | 2 | 遗留：部署脚本与环境差异、AI 引用质量标注集缺失；已修复：Qdrant 重复建索引、上传字段命名、积分扣费委托缺失、上传权限校验顺序 |
| 轻微 | 2 | 2 | 0 | 已修复：教师资料上传入口不明显、提示文案与错误码语义不一致 |

## 6.3　持续集成

CI 工作流位于 `.github/workflows/ci.yml`，在 push 到 main、develop、sprint/** 以及向 main/develop 发起 PR 时触发。后端 job 执行全量编译、单元测试、领域覆盖率门禁、Testcontainers 集成测试和报告归档；前端 job 执行安全渲染守卫、依赖安装、类型检查、构建和产物体积校验；镜像 job 仅在推送 main 时构建。

2026-12-03 起，S3 全量门禁收口：删除 Sprint 范围裁剪，根 POM 覆盖率阈值改为 0.70，集成测试改为 PR 与 push 均运行的硬门禁。表 6-3 的“最近 20 次运行通过率”取自 GitHub Actions `ci.yml`：统计区间为 2026-12-09 至 2026-12-15，20 次运行中 19 次成功、1 次失败，通过率 95%；失败运行为 PR `feat/backend-b12-admin-audit`（run #48265642383），原因是举报巡检分页按非唯一 `created_at` 排序导致集成测试顺序断言失败，提交 `816e1a29` 改为 `ORDER BY id DESC` 后同分支重跑通过。

**表 6-3　持续集成门禁**

| 检查项 | 触发条件 | 是否阻塞合并 | 当前状态 |
|---|---|---|---|
| 后端全量编译 | PR / push | 是 | 通过 |
| 后端单元测试与 ArchUnit | PR / push | 是 | 通过 |
| 领域覆盖率 ≥ 70% | PR / push | 是 | 通过 |
| Testcontainers 集成测试 | PR / push | 是 | 通过（CI 硬门禁；最近 20 次 19 次成功） |
| 前端 typecheck + build | PR / push | 是 | 通过 |
| 安全渲染守卫与体积预算 | PR / push | 是 | 通过 |
| 容器镜像构建 | push main | 视发布流程 | 配置完成 |
| 最近 20 次运行通过率 | PR / push | 否（统计项） | 95%（19/20；1 次失败） |

最近一次 main 分支运行记录：run #49483247198（2026-12-15，提交 da4c2e66），前端构建、后端构建与验证、容器镜像构建三个 Job 均为 success，整体耗时约 5 分 47 秒。截图可由 GitHub Actions 运行页导出。

**图 6-1　main 分支最近一次 CI 运行摘要**

> 数据来源：GitHub Actions run 49483247198；同一页面可查看各 Job 日志与测试报告 artifact。

# 7　部署与运行

## 7.1　环境要求

本地开发需要 JDK 21、Node.js 20、Python 3.11+、Docker、MySQL 8、Redis 7 和 Neo4j。Qdrant 与 Embedding 使用云服务时，需要配置对应 API Key 和 Qdrant 地址；离线环境需要替换为本地模型。表 7-1 给出最低环境。

**表 7-1　运行环境要求**

| 软件 | 版本要求 | 说明 |
|---|---|---|
| JDK | 21 | 项目 class 版本为 65，Java 17 无法运行 |
| Node.js | 20 | 与 CI 保持一致 |
| Python | 3.11+ | 在 `backend/ai-service/.venv` 安装依赖 |
| Docker / Compose | 最新稳定版 | 启动 MySQL、Redis、Neo4j；Testcontainers 需要 Docker |
| MySQL | 8.0 | 默认数据库 campus_overflow |
| Redis | 7 | 会话、缓存与限流 |
| Neo4j | 5.x | 关系查询扩展能力 |
| Qdrant / Embedding | 云服务或本地替代 | 需要网络与有效凭据 |

## 7.2　一键启动步骤

仓库提供 Dockerfile 与 CI 配置，但当前 `deploy/docker-compose.yml` 与实际本地启动脚本存在差异，干净环境一键启动仍需验证。为保证报告可执行，本节给出两种路径：优先使用仓库标准 Compose；若评委环境尚未完成脚本统一，则使用团队已验证的手动启动步骤。

标准路径（脚本统一后）：

```bash
git clone <仓库地址>
cd campus-overflow
git checkout v1.0-final
docker compose up -d
# 浏览器访问 http://localhost:5173
```

当前已验证的手动路径：

```bash
# 1. 启动中间件
docker start co-mysql-e2e co-redis neo4j

# 2. 启动后端（Windows 示例，JDK 21 绝对路径）
cd backend/co-bootstrap/target
"/c/Program Files/Java/jdk-21.0.10/bin/java.exe" -jar campus-overflow.jar \
  --spring.profiles.active=dev,demo --DB_PORT=3307 --DB_PASSWORD=<数据库密码>

# 3. 启动 AI 服务
cd backend/ai-service
.venv/Scripts/python.exe -m uvicorn app.main:app --host 0.0.0.0 --port 8000 --env-file .env

# 4. 启动前端
cd frontend
npm install
npm run dev -- --host localhost
```

启动后应检查：后端 `http://localhost:8080/actuator/health/readiness` 返回 UP；AI 服务 `http://localhost:8000/health` 返回 ok；前端 `http://localhost:5173` 返回 200；Swagger 可访问。数据库密码通过环境变量注入，不写入仓库。

## 7.3　测试账号

演示环境账号密码统一为 `123456`。表 7-2 列出学生、教师、助教和管理员账号。正式提交前应由团队确认是否保留演示密码，避免与安全要求冲突。

**表 7-2　测试账号**

| 角色 | 用户名 | 密码 | 说明 |
|---|---|---|---|
| 学生 A | 2023001 | 123456 | 小明 |
| 学生 B | 2023002 | 123456 | 小红 |
| 学生 C | 2023003 | 123456 | 小刚 |
| 学生 D | 2024117131 | 123456 | lyh |
| 教师 | T2001 | 123456 | 王老师 |
| 助教 | TA3001 | 123456 | 助教账号 |
| 管理员 | admin01 | 123456 | 系统管理员 |

# 8　总结与反思

## 8.1　目标达成情况

项目已达成任务书必做模块和主要选做能力：课程问答、投票采纳、声誉积分、搜索通知、资料库、RAG、AI 参考、教师审核、困惑点、周报、审计、举报和问题合并均形成可运行闭环。架构约束、领域覆盖率、集成测试和前端构建进入 CI 硬门禁，AI 失败恢复和积分计费规则已完成真机验证。

尚未完全达成的是过程证据与质量度量的完整归档：D3 已整理四个 Sprint 的故事点、待办、评审回顾和自绘燃尽图，并归档 GitHub Projects 看板、Backlog 与 Burn up 截图；最近 20 次 CI 通过率已按 GitHub Actions 记录统计为 95%；仓库未配置 Checkstyle、ESLint 与 Sonar，因此没有静态检查告警数据可报告。核心列表接口本地 50 并发压测已完成（P95 48.62 ms），但 AI 引用质量标注集仍需补充。这些事项不影响主要功能演示，但会影响总结报告的完整性和后续质量改进。

## 8.2　遗留问题与改进方向

表 8-1 列出已知限制。改进方向按优先级排序，建议在后续迭代中先完成部署脚本统一和 CI 证据归档，再开展 AI 引用质量评测。

**表 8-1　遗留问题与改进方向**

| 序号 | 问题 | 影响 | 改进方向 | Issue |
|---|---|---|---|---|
| 1 | Qdrant 与 Embedding 依赖云服务 | 离线或断网时 AI 检索不可用 | 引入本地向量模型与离线降级策略 | 未建 Issue |
| 2 | AI 引用质量缺少人工标注集 | 复杂问题的来源覆盖难以量化 | 建立问题—资料—引用标注集，计算召回率与引用准确率 | 未建 Issue |
| 3 | 部署脚本与实际环境存在差异 | 干净环境一键启动未充分验证 | 统一 Compose、环境变量和启动脚本 | 未建 Issue |
| 4 | 过程数据归档偏晚 | D3 已补故事点、4 张 Sprint 燃尽图、GitHub Projects 平台截图和评审回顾 | 从 Sprint 1 开始同步维护度量看板，开发过程中即时归档过程数据 | 未建 Issue |
| 5 | 重试与费用缺少更细粒度策略 | 连续重试可能带来成本或滥用 | 区分服务抖动与用户重复点击，设计限流和预算策略 | 未建 Issue |

## 8.3　成员个人收获

成员个人收获按产品负责人、AI / 后端、前端、Scrum Master / CI 四类职责概括，单条不超过 150 字；姓名按团队分工填写。

**表 8-2　成员个人收获**

| 成员 | 个人收获（不超过 150 字） |
|---|---|
| 秦子涵 | 负责产品需求梳理、身份与课程权限模块。通过四个 Sprint 的计划会、验收标准与评审会，学会把模糊需求拆成可追溯用户故事，并在跨模块协作中平衡功能范围与交付节奏。 |
| 罗宇昊 | 负责 AI 后端主链路，包括资料入库、RAG 召回、任务编排、教师审核与积分计费。解决了幂等扣费、失败重试和来源追踪问题，认识到领域边界、事务一致性和可验证测试的重要性。 |
| 陆子皓 | 负责 React 前端与页面联调，完成课程、问答、资料上传、审核与 AI 额度展示等入口。通过接口字段对齐、越权提示和异常反馈，提升了我对用户体验、类型约束与前后端契约的理解。 |
| 曾德崴 | 负责 Scrum 过程组织和 CI 质量门禁，推动覆盖率、集成测试、前端构建与架构约束进入硬门禁。通过 Sprint 回顾持续改进拆分粒度和合并流程，认识到稳定工程规范是并行协作的基础。 |

# 参考资料

[1] Spring. Spring Boot Reference Documentation[EB/OL]. (2026-12-15)[2026-12-15]. https://docs.spring.io/spring-boot/index.html.

[2] Spring. Spring Security Reference Documentation[EB/OL]. (2026-12-15)[2026-12-15]. https://docs.spring.io/spring-security/reference/index.html.

[3] React. React Documentation[EB/OL]. (2026-12-15)[2026-12-15]. https://react.dev/learn.

[4] Qdrant. Qdrant Documentation[EB/OL]. (2026-12-15)[2026-12-15]. https://qdrant.tech/documentation/.

[5] Model Context Protocol. MCP Documentation[EB/OL]. (2026-12-15)[2026-12-15]. https://modelcontextprotocol.io/docs.

[6] OWASP. Java HTML Sanitizer[EB/OL]. (2026-12-15)[2026-12-15]. https://owasp.org/www-project-java-html-sanitizer/.

[7] TNG ArchUnit. ArchUnit User Guide[EB/OL]. (2026-12-15)[2026-12-15]. https://www.archunit.org/userguide/html/000_Index.html.

[8] 本项目. CampusOverflow 架构决策记录[EB/OL]. (2026-12-15)[2026-12-15]. 仓库路径 `docs/adr/`.

[9] 本项目. CampusOverflow 后端开发计划与完成记录[EB/OL]. (2026-12-15)[2026-12-15]. 仓库路径 `docs/backend/`.

[10] 本项目. CampusOverflow 敏捷过程证据包[EB/OL]. (2026-12-15)[2026-12-15]. 仓库路径 `docs/defense/D3-agile/`.

# 附录 A　术语表

**表 A-1　术语表**

| 术语 | 解释 |
|---|---|
| Agent | 能围绕目标进行感知、规划、工具调用和反馈调整的智能体 |
| RAG | Retrieval-Augmented Generation，检索增强生成 |
| MCP | Model Context Protocol，模型与工具、数据源之间的通信协议 |
| 限界上下文 | DDD 中边界清晰、模型和语言相对独立的业务子域 |
| 六边形架构 | 通过端口与适配器隔离领域逻辑和外部技术的架构风格 |
| 用户故事 | 从用户视角描述需求的简短陈述 |
| 故事点 | 团队对用户故事相对工作量的估算单位 |
| Sprint | Scrum 中固定时长的迭代周期 |
| ADR | 架构决策记录，说明背景、备选方案、决定与后果 |
| Outbox | 与业务数据同事务写入的事件表，用于可靠发布领域事件 |
| 幂等 | 同一操作重复执行不会产生额外副作用 |
| CSRF | 跨站请求伪造，前端令牌头用于缓解该风险 |
| P95 | 95% 请求耗时不超过的响应时间值 |

# 附录 B　团队 AI 工具使用汇总

本项目在需求整理、代码实现、测试补充、文档撰写和答辩材料制作中使用了 AI 辅助工具。所有 AI 生成内容均需经过人工审查与可执行验证，涉及架构约束、积分账本、权限和测试断言的部分不得直接照搬。表 B-1 由团队成员按实际使用情况补充。

**表 B-1　AI 工具使用汇总**

| 工具 | 使用场景 | 使用成员 | 涉及模块或 PR | 人工验证方式 |
|---|---|---|---|---|
| WorkBuddy | 需求梳理、代码修改、测试与文档生成 | 团队协作使用 | AI / 后端、前端、CI、答辩材料 | 编译、测试、代码评审与真机联调 |
| GitHub Copilot | 未登记 | 未登记 | 未登记 | 未登记 |
| ChatGPT / Claude | 未登记 | 未登记 | 未登记 | 未登记 |
| 其他 | 未登记 | 未登记 | 未登记 | 未登记 |
| 未使用 AI 的成员 | 如无使用请在此说明 | 未登记 | — | — |
