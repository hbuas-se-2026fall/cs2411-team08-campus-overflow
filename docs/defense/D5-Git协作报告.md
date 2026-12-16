# D5 Git / GitHub 协作报告

> 对应模板 E。仓库地址、Sprint 与 PR 对应关系取自 D3 敏捷过程证据包；提交数、PR 数、Review 记录与 Issue 数于 2026-12-15 通过 GitHub API 与本地 `git shortlog --no-merges origin/main` 核实，统计口径在表下注明。分支保护设置与页面截图仍需仓库管理员核对。

## 1. 仓库基本信息

| 项目             | 内容                                                                 |
| -------------- | ------------------------------------------------------------------ |
| 仓库地址           | https://github.com/hbuas-se-2026fall/cs2411-team08-campus-overflow |
| 最终标签           | 未创建（当前本地与远端均无标签，定稿后由团队打 `v1.0-final`）                              |
| 主分支            | `main`                                                             |
| 开发分支           | `develop`、`sprint/**`、`feature/**`、`fix/**`、`test/**`              |
| 分支保护规则         | 待管理员复核并截图（API 需仓库管理员权限；现有 PR 均通过合并进入 main）                         |
| 总提交数（不含合并提交）   | 48（`origin/main`，另有合并提交 32 次）                                      |
| 已合并 PR / 开放 PR | 27 / 1（#17 仍 open，其能力由 #20、#24 分批交付；#28 已于 2026-12-15 合并）          |
| 关闭 Issue 数     | 0（仓库未启用独立 Issue 台账；28 个 issue API 条目均为 PR）                         |

## 2. 分支策略

项目采用 GitHub Flow 与 Sprint 分支结合的策略：

- `main`：始终保留可发布状态，仅通过 PR 合并。
- `develop`：Sprint 集成分支，用于合并已完成的功能分支。
- `sprint/**`：Sprint 阶段性集成分支，CI 在 push 时触发。
- `feature/**`：单个用户故事或功能模块的短生命周期分支。
- `fix/**`：缺陷修复分支。
- `test/**`：测试补充或测试基础设施分支。

推荐命名：

```text
feature/US-08-material-upload
feature/US-09-ai-quota
fix/45-vote-count
test/answer-accept
docs/defense-materials
```

### 2.1　Sprint 与 PR 追溯

| Sprint | 起止日期 | 交付范围 | 对应 PR | 状态 |
|---|---|---|---|---|
| Sprint 1 | 2026-11-04 至 2026-11-25 | 平台基础、账号、课程、人工问答与渐进式门禁 | #1–#7 | 已合并 |
| Sprint 2 | 2026-11-26 至 2026-12-03 | 声誉积分、悬赏、搜索、通知与排行榜 | #8–#14 | 已合并 |
| Sprint 3 | 2026-12-03 至 2026-12-09 | 课程资料、RAG、AI 参考、教师审核与来源治理 | #15–#21；#17 仍 open，能力由 #20/#24 分批交付 | 部分合并 |
| Sprint 4 | 2026-12-09 至 2026-12-15 | 困惑点、周报、重复合并、管理治理、终态门禁与失败重试；AI 额度计费与教师资料上传补充交付 | #22–#27、#28 | 已合并 |

> 来源：D3 `product-backlog.md` 与 `sprint-1.md` 至 `sprint-4.md`。PR 数量、合并状态与 Review 记录已于 2026-12-15 通过 GitHub API 复核：共 28 个 PR，其中 27 个已合并，仅 #17 仍 open。

## 3. 提交规范

采用约定式提交，提交信息关联 Issue：

```text
feat(question): 支持为问题添加 1–5 个标签 (#12)
fix(vote): 修复重复投票导致票数错误 (#45)
test(answer): 补充非提问者采纳答案的越权测试
docs(readme): 补充 docker compose 启动说明
```

PR 描述至少包含：背景、改动清单、测试结果、截图、兼容性说明，并使用 `Closes #编号` 关联 Issue。

## 4. 成员贡献统计

| 成员 / GitHub 账号 | 提交数（不含合并） | 合并 PR 数 | 参与 Review 的 PR 数 | 有实质意见的 Review 数 | 关闭 Issue 数 | 主要负责模块 |
|---|---:|---:|---:|---:|---:|---|
| Jianyanya | 7 | 3 | 1 | 0 | 0 | 产品负责人；身份、课程与前端起步 |
| Ra1ntrail | 6 | 3 | 0 | 0 | 0 | 前端 F01–F15 |
| lyh0831-hub | 27 | 13 | 4 | 0 | 0 | AI / 后端 B01–B14 |
| Loveyilisi | 8 | 8 | 4 | 3 | 0 | Scrum Master；CI 质量门禁与合并收口 |

> 统计口径：提交数由 `git shortlog -sne --no-merges origin/main` 合并同一成员的不同 author 名/邮箱得到（lyh0831-hub 对应 `luoyu` 27 次；Jianyanya 对应 `jian yan` 与 `jianyanya` 共 7 次；Ra1ntrail 两个邮箱共 6 次）；合并 PR 数按 GitHub PR 作者统计；Review 统计来自 GitHub Reviews API，其中“有实质意见”指 Review body 非空且为 `CHANGES_REQUESTED`。GitHub Contributors 页显示的 35/26/12/7 包含合并提交，未用于本表“不含合并”口径。
>
> 代码行数只作参考，不作为主要贡献依据。
>
> 合计 48 次非合并提交、27 个已合并 PR、9 次 Review（其中 3 次有实质修改意见）。

## 5. 统计命令

在仓库根目录运行：

```bash
# 每人提交数（不含合并提交）
git shortlog -sne --no-merges main

# 已合并 PR 按作者统计
gh pr list --state merged --limit 500 \
  --json author --jq '.[].author.login' | sort | uniq -c

# 每人提交的 Review 次数
gh pr list --state merged --limit 500 --json number --jq '.[].number' \
  | xargs -I % gh api repos/{owner}/{repo}/pulls/%/reviews \
  --jq '.[].user.login' | sort | uniq -c

# 按日期统计提交分布
git log --no-merges --date=short --pretty=format:'%ad' main | sort | uniq -c
```

## 6. Code Review 示例

| PR | 作者 | 评审人 | 评审意见摘要 | 作者的修改 | 修改提交 |
|---|---|---|---|---|---|
| #23 | lyh0831-hub | Loveyilisi | 排序键非唯一，分页不稳定，建议 `ORDER BY id DESC` | 提交 816e1a29 改为按唯一键 id 排序并补充顺序断言 | 816e1a29 |
| #17 | lyh0831-hub | Loveyilisi | bootstrap 构建失败，请检查具体问题并修改 | 将能力拆分到 #20、#24 分批交付，避免单体大 PR 阻塞评审 | #20、#24 |
| #5 | lyh0831-hub | Loveyilisi | CI 构建失败 | 修复构建问题后合并，CI 恢复通过 | 修复后合并 |

> 其余 Review 为无正文的 `APPROVED`：Loveyilisi 评审 #2，Jianyanya 评审 #3，lyh0831-hub 评审 #6、#12、#13、#16。

上表 3 条为有正文的实质评审意见，共占全部 9 次 Review 的三分之一；答辩时优先展示 PR #23 的“发现问题—修改—复跑通过”闭环。

## 7. 提交时间分布

基于 `git log --no-merges --date=short origin/main` 的统计（2026-10-27 至 2026-12-15）：

| 阶段 | 日期范围 | 非合并提交数 |
|---|---|---:|
| 初始框架 | 2026-10-27 | 1 |
| Sprint 1 | 2026-11-04 至 2026-11-25 | 13 |
| Sprint 2 | 2026-11-26 至 2026-12-03 | 10 |
| Sprint 3 | 2026-12-04 至 2026-12-09 | 18 |
| Sprint 4 | 2026-12-10 至 2026-12-15 | 6 |
| 合计 | — | 48 |

各有提交的日期为：11-04（2）、11-12（3）、11-19（6）、11-23（1）、11-25（1）、11-26（3）、12-02（1）、12-03（6）、12-08（3）、12-09（15）、12-10（5）、12-15（1）。提交明显集中在 Sprint 收口日（11-19、12-03、12-09、12-10），与 D3 的评审、合并节奏一致；Sprint 3 提交量最高，反映 RAG、审核与治理链路集中在该阶段交付。GitHub Insights 截图可在仓库 Insights 页按周维度导出。

## 8. 协作问题复盘

| 项目 | 内容 |
|---|---|
| 冲突或集成失败 1 | #17 单体 PR 过大、长期未合并，AI 能力交付与评审困难 |
| 发生原因 1 | RAG、审核、治理与来源能力集中在同一 PR，变更范围超出可评审粒度 |
| 解决过程 1 | 拆分为 #20（B10-1～B10-3）与 #24（B14-1）分批交付；已验收能力不丢弃 |
| 预防措施 1 | 后续按 BXX-1/BXX-2 小批次提交，每批附测试与文档 |
| 冲突或集成失败 2 | Sprint 3 合并遗留冲突标记导致 GitHub Actions workflow 语法错误 |
| 发生原因 2 | 多分支同时修改 CI 配置，合并时未及时发现残留冲突标记 |
| 解决过程 2 | 由 #18 清理冲突标记并恢复 S3 全量门禁 |
| 预防措施 2 | CI 配置变更单独评审；合并前检查冲突标记与 workflow 语法 |
| 冲突或集成失败 3 | Sprint 4 B12 管理端分支 `feat/backend-b12-admin-audit` 集成测试失败（CI run #48265642383） |
| 发生原因 3 | 举报巡检分页按 `created_at DESC` 排序；同事务写入的多条举报时间相同，非唯一排序键在 MySQL 中不保证稳定顺序，导致 `ReportAdminQueryIT` 翻页顺序断言失败 |
| 解决过程 3 | 提交 `816e1a29` 改为 `ORDER BY id DESC`，补充顺序断言；同分支重跑 CI（run #48267937898）通过 |
| 预防措施 3 | 分页排序必须使用唯一键；集成测试覆盖同秒写入与翻页稳定性 |
| 关联 PR / Issue | #17、#18、#20、#24；`feat/backend-b12-admin-audit`（run #48265642383 / #48267937898） |

## 9. 协作结论

项目通过短生命周期分支、约定式提交、CI 硬门禁和 Code Review 保持可追溯性。D3 的 Sprint 与 PR 对照、提交数、Review 示例、Issue 数和提交时间分布均已按 GitHub 与本地仓库数据回填，能够支撑四个迭代的范围与个人贡献核验；仍需仓库管理员补充分支保护设置截图与 GitHub Insights 页面截图。
