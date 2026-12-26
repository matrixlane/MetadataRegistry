## 1. 关联统计与查询 DTO 及底层服务

- [x] 1.1 定义覆盖率统计与明细查询 DTO（`AssociationCoverageSummary`、`AssociationCoverageGroup`、`AssociationLinkRow`、`AssociationTargetRef`、`AssociationQueryMode`、`CdConsistencyStatus`、`ItemAssociationsSummary`），验证 `mvn test-compile` 通过
- [x] 1.2 实现 `AssociationAnalyticsService`（基于 `JdbcTemplate` + `DialectSqlEnv`）：支持四类关联覆盖率统计（含 `registrationStatus` 分组与过滤），并通过单元测试验证 SQL 形态与统计计算
- [x] 1.3 扩展 `AssociationAnalyticsService` 支持 `queryLinks`（`ALL`、`LINKED`、`UNLINKED`、`BY_SOURCE`、`BY_TARGET`、`CD_MISMATCH`）及 `getItemAssociations(itemId, itemType)`，并通过 SQLite 集成测试验证真实数据下的过滤、分页与三状态判定

## 2. REST 只读接口与 MCP 工具接入

- [x] 2.1 新增 `AssociationAnalyticsController`（`GET /api/v1/associations/coverage`、`GET /api/v1/associations/query`），并通过控制器/MockMvc 测试验证参数绑定与 `ApiResponse` 输出
- [x] 2.2 新增 MCP 只读工具 `GetAssociationCoverageTool`（`get-association-coverage`）与 `QueryAssociationLinksTool`（`query-association-links`），并在 `MetadataReadToolsTest` 验证 schema、参数校验与错误透传
- [x] 2.3 扩展 `GetItemDetailTool` 对四类核心实体附带 `associations` 详情，并在 `MetadataReadToolsTest` 验证向后兼容性

## 3. 端到端验证与文档同步

- [x] 3.1 更新 `McpToolCatalogTest`（只读工具数量 8→10）与 `McpEndToEndSmokeTest`（验证 `get-association-coverage`、`query-association-links`、`get-item-detail` 真实协议调用），运行 `mvn test` 验证全组 MCP 与分析测试通过
- [x] 3.2 同步更新 `README.md` MCP 工具清单与说明
