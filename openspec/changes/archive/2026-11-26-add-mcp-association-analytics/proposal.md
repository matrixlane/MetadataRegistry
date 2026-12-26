# Proposal: add-mcp-association-analytics

## Why

当前 MCP 服务端已提供 8 个只读元数据工具，但 `search-metadata`、`browse-data-dictionary` 与 `get-item-detail` 仅返回受管链通用字段，无法检查 ISO/IEC 11179-31 核心四实体（数据元、数据元概念、概念域、值域）之间的标准关联情况。业务方与 AI Agent 需要直接统计覆盖率（如“现在所有数据元都关联了数据元概念了吗？”）、钻取未关联或按目标反查明细，以及核查跨多跳链路的概念域一致性。

## What Changes

- 后端新增 `AssociationAnalyticsService`（基于 `JdbcTemplate` + `DialectSqlEnv` 标量 SQL，兼容 SQLite / SQL Server / 达梦三方言），支持四类核心关联（`data-element-meaning`、`data-element-domain`、`data-element-concept-domain`、`value-domain-meaning`）的覆盖率统计、复杂条件钻取与多跳一致性核查（`DE → DEC → CD` vs `DE → VD → CD`）。
- 新增 REST 只读控制器端点 `GET /api/v1/associations/coverage` 与 `GET /api/v1/associations/query`，统一返回 `ApiResponse<T>`。
- MCP 服务端新增 2 个只读工具：`get-association-coverage`（覆盖率统计与分组汇总）与 `query-association-links`（关联明细钻取与多跳一致性核查）。
- 扩展既有 MCP 工具 `get-item-detail`：对四类核心实体向后兼容地附加 `associations` 字段，展示其正向/反向直接关联详情与引用计数。

## Capabilities

### New Capabilities

- `association-analytics`: 核心四实体标准关联的覆盖率统计、复杂条件明细钻取与多跳概念域一致性核查能力（后端 Service 与 REST 只读 API）。

### Modified Capabilities

- `mcp-server`: 只读工具面新增 `get-association-coverage`、`query-association-links` 两项工具，并扩展 `get-item-detail` 对四类实体的关联详情输出。

## Impact

- **后端（`metadata-registry-web`）**：新增 `AssociationAnalyticsService`、`AssociationAnalyticsController`、相关 DTO，以及 `mcp/tool/GetAssociationCoverageTool.java`、`mcp/tool/QueryAssociationLinksTool.java`；扩展 `GetItemDetailTool.java`。
- **API**：新增 `/api/v1/associations/coverage` 与 `/api/v1/associations/query`（只读 GET），不破坏任何既有端点契约。
- **前端**：无变更。
- **数据库**：零 schema 变更、零迁移脚本。
- **文档**：同步更新 `README.md` MCP 工具清单。
