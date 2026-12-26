# Design: add-mcp-association-analytics

> 经用户确认的总体设计稿：`docs/superpowers/specs/2026-11-26-mcp-association-analytics-design.md`。

## Context

- 既有 `MetadataSearchService` 使用 `JdbcTemplate` + `DialectSqlEnv` 标量 SQL 适配 SQLite / SQL Server / 达梦三方言，避免 JPA `JOINED` 继承在 SQLite 下触及 64 表 join 上限。
- 既有 `StandardAssociationType` 已定义 ISO/IEC 11179-31 核心四实体间的四类标准关联。

## Goals / Non-Goals

- **Goals**：
  - 提供三方言兼容的标量 SQL 统计与钻取服务 `AssociationAnalyticsService`；
  - 暴露 REST 只读接口与 2 个语义级 MCP 只读工具，并向后兼容地扩展 `get-item-detail`；
  - 零数据库 schema 变更。
- **Non-Goals**：
  - 不修改前端 UI；
  - 不新增写入或修改关联的 MCP 工具。

## Decisions

### D1：查询实现 = `JdbcTemplate` + `DialectSqlEnv` 标量 SQL
- 备选：JPA Repository / `ItemAssociationService` 内存聚合 → 被否（SQLite 64 表 join 风险及全量统计 N+1 开销）。

### D2：MCP 工具粒度 = 2 个新工具 + 扩展 `get-item-detail`
- `get-association-coverage` 与 `query-association-links` 参数化覆盖四类关联，避免工具清单膨胀；`get-item-detail` 对四类实体附加 `associations` 字段，保留既有顶层字段不变。

### D3：多跳概念域一致性口径（`CD_MISMATCH`）
- 对受管 `DataElement` 比对 `DEC → CD`（经 `data_element_concept_domain`）与 `VD → CD`（经 `value_domain.conceptual_domain_id`）：
  - `CONSISTENT`：两侧均非空且 `vdCdId ∈ decCdIds`；
  - `MISMATCH`：两侧均非空且 `vdCdId ∉ decCdIds`；
  - `INCOMPLETE_CHAIN`：`DEC`、`VD` 或任一侧 `CD` 缺失。

## Risks / Trade-offs

- **方言 SQL 差异**：`COUNT(DISTINCT ...)`、分页语法（SQL Server `OFFSET/FETCH` vs SQLite/DM `LIMIT/OFFSET`）及表名大小写通过 `DialectSqlEnv` 统一封装，并以单元测试 + SQLite 集成测试验证。
- **`get-item-detail` 返回结构变化**：对非四类实体完全保持原 `AdministeredItemResponse`；对四类实体在 JSON 中保留全部既有字段并追加 `associations`，确保既有调用方兼容。
