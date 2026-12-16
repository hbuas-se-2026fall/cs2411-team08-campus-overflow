# D3 敏捷过程证据包

本目录对应《CampusOverflow 团队项目答辩资料模板》模板 C，用于证明项目按 Sprint 迭代开发，并支撑需求、代码、测试与评审之间的追溯。

## 目录说明

| 文件 | 内容 |
|---|---|
| `product-backlog.md` | 产品待办列表、用户故事、优先级、Sprint 与验收标准 |
| `sprint-1.md` | 平台运行基础、账号、课程与成员权限 |
| `sprint-2.md` | 问答、投票采纳、声誉积分、搜索通知与排行榜 |
| `sprint-3.md` | 课程资料、RAG、AI 参考、教师审核与来源治理 |
| `sprint-4.md` | 治理扩展、可靠性收口、AI 额度计费与资料上传 |
| `burndown/` | 各 Sprint 燃尽图与总览图（自绘整理图） |
| `assets/projects/` | GitHub Projects 平台看板、Backlog 与 Insights 截图 |

## 证据边界

- 仓库中已存在的 Sprint 目标、模块完成记录、CI 收口记录和 B14-2 可靠性记录已纳入本证据包。
- 四个 Sprint 的日期、目标、故事点（合计 124 点）、评审与回顾要点已按仓库交付记录整理，燃尽图为自绘整理图并已归档至 `burndown/`。
- 过程燃尽证据采用 `burndown/` 下 4 张 Sprint 燃尽图（`burndown-sprint-1.png` 至 `burndown-sprint-4.png`）和 1 张总览图（`burndown-overview.png`），依据仓库交付记录整理，含理想线与实际线，不冒充 GitHub Projects 平台导出。
- 2026-12-15 已从 GitHub Projects 平台导出 Board、Backlog 与 Insights Burn up 截图并保存至 `assets/projects/`，作为平台原始证据补充，不替代上述按故事点绘制的燃尽图。
- 仓库未启用独立 Issue 台账，因此无法提供 Issue 关闭时间与提交时间的对照。

## 过程证据采用方式

- 燃尽图：采用 `burndown/` 下 `burndown-sprint-1.png` 至 `burndown-sprint-4.png` 四张 Sprint 燃尽图，以及 `burndown-overview.png` 总览图；横轴为工作日、含理想线与实际线，数据与 `sprint-1.md` 至 `sprint-4.md` 的点数表一致。
- 说明：上述图表依据仓库交付记录整理，不使用估算值冒充过程记录，也不表述为 GitHub Projects 平台导出截图。
- 其他可选补充：PR 中 `Closes #编号` 的关联记录截图。

## GitHub Projects 平台看板证据（2026-12-15 归档）

看板 `CampusOverflow 敏捷看板` 已关联仓库并导入 28 个 PR（27 个已合并 + #17 open），按 4 个 Iteration 分配故事点 43 / 29 / 39 / 13。截图位置：`assets/projects/`。

| 文件 | 内容 |
|---|---|
| `board-overview.png` | Board 视图：Todo 0、In progress 1（PR #17）、Done 27，Estimate 合计 124 |
| `backlog-by-iteration.png` | Backlog 按 Iteration 分组：S1 #1–#7 共 43 点；S2 #8–#14 共 29 点；S3 #15–#21 共 39 点；S4 #22–#28 共 13 点 |
| `insight-burnup.png` | Insights → Burn up：过滤 `is:pr` 共 28 个条目，展示 Completed / Open 累计曲线 |

说明：

- GitHub Projects 的 Iteration 要求日期连续、不能重叠，因此平台页面显示 S1 11-04~11-25、S2 11-26~12-03、S3 12-04~12-09、S4 12-10~12-15；与本文档边界日（S2/S3 同为 12-03、S3/S4 同为 12-09）相差一天，系平台日期规则所致。PR 归属、各 Sprint 故事点与 D3 完全一致。
- Insights 原生仅提供 Burn up（累计完成），统计单位为条目数且无理想线；`burndown/` 下 4 张按故事点绘制、含理想线与实际线的燃尽图仍是过程主证据，本处 Burn up 截图作为平台原始趋势补充。
- #17 保持 open 故位于 In progress；#28 为 Sprint 4 补充交付，计 0 点、状态 Done。
