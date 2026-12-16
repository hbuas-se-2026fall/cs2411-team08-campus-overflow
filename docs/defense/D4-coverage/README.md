# D4 覆盖率报告说明

本目录用于存放最终 `v1.0-final` 标签对应的 JaCoCo HTML 与 CSV 报告。

## 2026-12-15 本地重生成结果

- 后端 476 条单元与架构测试全部通过。
- 首次执行时，JaCoCo 默认 `destfile` 位于包含中文的项目路径，执行数据未能落盘，报告阶段提示“Skipping JaCoCo execution due to missing execution data file”。
- 使用纯英文路径作为 `destFile` 与 `dataFile` 后重新执行，成功生成覆盖率报告。

可复现命令（Git Bash）：

```bash
mvn -B -f backend/pom.xml clean verify -DskipITs \
  -Djacoco.skip=false \
  -Djacoco.destFile=/tmp/jacoco-all.exec \
  -Djacoco.dataFile=/tmp/jacoco-all.exec
```

## 领域覆盖率

| 模块 | 行覆盖率 | 分支覆盖率 | 门禁 |
|---|---:|---:|---:|
| co-identity-domain | 86.0%（166/193） | 69.8%（67/96） | 行覆盖率 ≥ 70% |
| co-qa-domain | 83.9%（349/416） | 82.3%（107/130） | 行覆盖率 ≥ 70% |
| co-reputation-domain | 90.7%（284/313） | 91.0%（91/100） | 行覆盖率 ≥ 70% |
| co-discovery-domain | 78.8%（327/415） | 71.8%（135/188） | 行覆盖率 ≥ 70% |
| co-ai-domain | 83.1%（350/421） | 63.5%（87/137） | 未设领域覆盖率硬门禁 |

分支覆盖率按 JaCoCo XML 的 `BRANCH` 计数器计算：`covered / (covered + missed)`。`co-ai-domain` 当前分支覆盖率较低，作为后续测试补充方向，不将未设门禁写成达标。

## 集成测试复跑（2026-12-15）

- 命令：`mvn -o -pl co-bootstrap -am verify`（8 个 `*IT` 类，Testcontainers MySQL 8.0.39，耗时约 4 分钟）。
- 结果：38 条集成测试全部通过（失败 0、错误 0、跳过 0）。
- 明细：AiRunWatchdogIT 1、AuditLogQueryIT 7、DuplicateMergeIT 7、CampusOverflowFlowIT 3、GovernanceRuleIT 3、PlatformFoundationsIT 4、QuestionMergeIT 7、ReportAdminQueryIT 6。
- failsafe XML 报告归档于 `failsafe-reports/`。

## 性能基准（2026-12-15）

- 对象：`GET /api/v1/questions?courseId=1&page=1&size=20`，50 并发、5 s 预热、60 s 持续，0 错误。
- 结果：103,307 次请求，吞吐量 1,718.8 req/s，P50 26.66 ms，P95 **48.62 ms**，P99 69.31 ms（NFR-01 目标 < 500 ms）。
- 明细、逐请求耗时与脱敏脚本见 `performance/`；仅代表本地回环、小数据集（12 条问题）单读接口，不代表生产容量结论。

## 报告位置

`performance/` 保存压测摘要、逐请求耗时、脚本与说明；`domains/` 下保存五个领域模块的 JaCoCo HTML 报告，每个目录的 `index.html` 为入口；对应的 `jacoco.xml` 与 `jacoco.csv` 也包含在各模块报告目录中。最终提交时仍应从 CI 的 `backend-test-reports` artifact 或 `v1.0-final` 标签重新导出并核对，不得用本轮报告冒充最终标签结果。
