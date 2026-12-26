# MCP 核心四实体关联统计与复杂查询实施计划

> 依据：`docs/superpowers/specs/2026-11-26-mcp-association-analytics-design.md` 与 `openspec/changes/add-mcp-association-analytics/`

## 任务清单

1. **Task 1.1 — 关联分析 DTO**
   - 在 `io.github.matrixlane.metadataregistry.web.dto.association` 新增枚举与 Java record：`AssociationQueryMode`、`CdConsistencyStatus`、`AssociationCoverageGroup`、`AssociationCoverageSummary`、`AssociationTargetRef`、`AssociationLinkRow`、`ItemAssociationsSummary`。
2. **Task 1.2 & 1.3 — `AssociationAnalyticsService`（TDD）**
   - 先编写单元测试 `AssociationAnalyticsServiceTest` 与 SQLite 集成测试 `AssociationAnalyticsIntegrationTest`（红灯）。
   - 实现 `AssociationAnalyticsService`：基于 `JdbcTemplate` + `DatabaseEnvironment` 标量 SQL，三方言兼容（SQL Server `TOP 1` / `OFFSET FETCH`，SQLite/DM `LIMIT 1` / `LIMIT OFFSET`），覆盖 `getCoverage`、`queryLinks`（6 种模式）、`getItemAssociations`。
3. **Task 2.1 — `AssociationAnalyticsController`**
   - 新增 `GET /api/v1/associations/coverage`、`GET /api/v1/associations/query`，统一返回 `ApiResponse<T>`。
   - 编写 `AssociationAnalyticsControllerTest` 验证参数绑定与响应结构。
4. **Task 2.2 & 2.3 — MCP 工具与详情扩展（TDD）**
   - 先在 `MetadataReadToolsTest` 增加 `GetAssociationCoverageTool`、`QueryAssociationLinksTool`、`GetItemDetailTool` 关联扩展测试（红灯）。
   - 实现 `GetAssociationCoverageTool`（`get-association-coverage`）、`QueryAssociationLinksTool`（`query-association-links`），扩展 `GetItemDetailTool` 对四类实体附带 `associations`。
5. **Task 3.1 & 3.2 — 端到端冒烟与文档同步**
   - 更新 `McpEndToEndSmokeTest` 验证新增工具及 `get-item-detail`；运行 `mvn test` 全量目标测试。
   - 更新 `README.md` MCP 工具清单。
