# 核心列表接口性能验证（2026-12-15）

## 测试目的

验证 NFR-01：50 并发时核心列表接口 P95 延迟低于 500 ms。测试对象为课程问题列表接口（分页查询）：

```text
GET /api/v1/questions?courseId=1&page=1&size=20
```

## 环境与方法

| 项目 | 内容 |
|---|---|
| 日期 | 2026-12-15 |
| 代码版本 | 分支 `feature/ai-quota-material-upload`，提交 `8014b42` |
| 被测服务 | `backend/co-bootstrap/target/campus-overflow.jar`（OpenJDK 21，dev profile） |
| 数据库 | MySQL 8.0.39，`127.0.0.1:3307`，库 `campus_overflow`（7 个用户、3 门课程、12 条问题） |
| Redis | `127.0.0.1:6379`（Spring Session） |
| 压测端 | Python 3.13，50 个线程，HTTP/1.1 keep-alive，使用已登录学生会话 |
| 流程 | 5 秒预热后持续压测 60 秒，记录每个请求的客户端端到端耗时 |
| 原始数据 | `latencies.csv`（103,307 行逐请求耗时） |
| 摘要 | `summary.json` |
| 脚本 | `loadtest.py`（从环境变量 `COOKIE` 读取会话 Cookie，仓库不保存会话值） |

复现方式：启动后端并登录取得会话后，执行

```bash
COOKIE='SESSION=...; XSRF-TOKEN=...' python docs/defense/D4-coverage/performance/loadtest.py
```

## 结果

| 指标 | 数值 |
|---|---:|
| 并发线程数 | 50 |
| 有效压测时长 | 60.1 s |
| 总请求数 | 103,307 |
| 错误数 | 0 |
| 吞吐量 | 1,718.8 req/s |
| 平均延迟 | 29.07 ms |
| P50 | 26.66 ms |
| P90 | 39.01 ms |
| P95 | **48.62 ms** |
| P99 | 69.31 ms |
| 最大延迟 | 224.50 ms |

结论：本地 50 并发下 P95 为 **48.62 ms**，低于 NFR-01 的 500 ms 目标，错误数为 0。

## 边界说明

- 本测试为**本地回环网络、单接口、小数据集**（12 条问题、分页 20 条）的基准验证，不代表生产网络、大数据量或混合读写场景的容量结论。
- 仅验证“当前实现”的延迟，未做“移除索引/缓存前后”的对照实验，因此报告不给出优化前后加速比。
- 压测使用 dev profile（日志级别较细），生产环境日志级别更低；本次结果保守但仍是本地环境数据。
- 测试仅覆盖读接口；写接口、AI 生成、Qdrant 检索与并发一致性不在此次负载脚本范围内。
