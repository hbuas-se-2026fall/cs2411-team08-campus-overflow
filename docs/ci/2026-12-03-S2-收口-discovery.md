# CI 变更记录：S2 收口——discovery 纳入门禁（B07）

**日期**：2026-12-03 ｜ **负责人**：CI（质量） ｜ **状态**：已完成，待 PR 合并
**分支**：`feature/27-ci-s2-discovery-gate` ｜ **关联**：ADR-009（8.3 节 S2 行）、指导书 T0-04
**前置**：B07（搜索/推荐/通知/排行榜）代码已合入 main，discovery 上下文 0 处 TODO 残留

## 本批改动清单

| # | 文件 | 改动 |
| --- | --- | --- |
| 1 | `.github/workflows/ci.yml` | `SPRINT_MODULES` 追加 `co-discovery/co-discovery-domain`、`co-discovery/co-discovery-application`（列子模块，`-pl` 不展开聚合模块）；顶部注释 S2 标"当前，收口" |
| 2 | `backend/co-discovery/co-discovery-domain/pom.xml` | 覆盖 `domain.coverage.minimum=0.70`（`check-domain-coverage` 插件起始代码已就位） |
| 3 | `docs/adr/009-渐进式质量门禁.md` | S2 行标"已完成收口"，记录 discovery 实测覆盖率 |

## 验证结果（本地实跑）

```bash
$ mvn -B -f backend/pom.xml verify -DskipITs -Djacoco.skip=false \
    -pl co-discovery/co-discovery-domain,co-discovery/co-discovery-application -am
# BUILD SUCCESS；Tests run: 15（discovery application）+ 5（domain）+ 2（shared-kernel），0 失败

# 覆盖率基线（jacoco.csv 实测）：
co-discovery-domain:       行 65/81  = 80.2%   （阈值 0.70，余量充足）
co-discovery-application:  行 87/117 = 74.4%
```

## 明确不做

- 不加 `co-discovery-interfaces`（无测试类，纳入只增加构建时间不增加约束，与其他上下文口径一致）；
- 不动集成测试 `continue-on-error`（S3 转硬门禁）；
- 不动前端 job（F07–F09 已被现有 typecheck/build 与守卫覆盖）；
- 不动根 POM 阈值（保持 0，S3 收口时统一改为 0.70）。

## 提交方式

- 纯 CI 变更，B07 代码已在 main，**无合并顺序风险**，可独立合并；
- 提交信息：`ci: S2 收口——co-discovery 纳入门禁并设覆盖率阈值 (#<Issue号>)`；
- 合并后 develop/main 应保持全绿（本批只扩大"必须为绿"范围，且实测已达标）。

## 合并前自查

- [x] YAML 可解析（`python -c "import yaml,io; yaml.safe_load(io.open('.github/workflows/ci.yml',encoding='utf-8'))"`)
- [x] 新范围 `mvn verify`：discovery 15 个测试全绿，覆盖率 80.2% ≥ 70%
- [ ] CI 首轮全绿（待 PR 触发后确认）

## 红线声明

本批只做两件事：扩大 `SPRINT_MODULES`、提高覆盖率阈值。
未使用 `-Dmaven.test.failure.ignore`，未 `@Disabled`，未删除测试或修改任何断言。

## 下一步（S3 收口预告）

B08（课程资料与知识入库）落地后执行 S3：删除 `SPRINT_MODULES` 恢复全量、根 POM 阈值 0→0.70、
集成测试删除 `continue-on-error` 转硬门禁。届时需先本地验证：全量单测绿、4 个 domain 全部 ≥70%、
`CampusOverflowFlowIT` 本地跑绿一次。待决项：IT 是否在 PR 上运行（建议是）。
