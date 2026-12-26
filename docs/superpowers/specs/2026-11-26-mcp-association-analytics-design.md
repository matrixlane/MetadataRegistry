# 核心四实体关联统计与复杂查询设计稿（MCP + REST + Service）

- 日期：2026-11-26
- 状态：待用户确认
- 流程：`superpowers-openspec-superpowers-workflow` 第 4 步产物；确认后进入 OpenSpec 提案与规范拆解

## 1. 背景与目标

当前 MCP 服务端已提供 15 个工具（8 只读 + 7 受控写入），但 `search-metadata`、`browse-data-dictionary`、`get-item-detail` 均基于统一搜索视图 `AdministeredItemResponse`，仅包含受管链通用字段（标识、版本、注册状态、指称标签等），无法回答诸如：
- “现在所有数据元都关联了数据元概念了吗？”
- “哪些数据元缺少值域或数据元概念？”
- “某值域被哪些数据元引用？某概念域关联了哪些数据元概念与值域？”
- “数据元经由 `DEC → CD` 与经由 `VD → CD` 到达的概念域是否一致？”

本设计围绕 ISO/IEC 11179-31:2023 §7.2.3 / §7.4.4.1 / §7.6.3 定义的四类核心标准关联（对应既有枚举 `StandardAssociationType`），提供覆盖率统计、复杂条件钻取、多跳链路一致性核查与条目详情关联补全：

1. `DATA_ELEMENT_MEANING`（`data-element-meaning`）：`Data_Element` 0..* → 0..1 `Data_Element_Concept`（`mdr.data_element.data_element_concept_id`）
2. `DATA_ELEMENT_DOMAIN`（`data-element-domain`）：`Data_Element` 0..* → 0..1 `Value_Domain`（`mdr.data_element.value_domain_id`）
3. `DATA_ELEMENT_CONCEPT_DOMAIN`（`data-element-concept-domain`）：`Data_Element_Concept` 0..* ↔ 0..* `Conceptual_Domain`（`mdr.data_element_concept_domain`）
4. `VALUE_DOMAIN_MEANING`（`value-domain-meaning`）：`Value_Domain` 0..* → 0..1 `Conceptual_Domain`（`mdr.value_domain.conceptual_domain_id`）

## 2. 范围

- **纳入范围**：
  - 后端新增 `AssociationAnalyticsService`（标量 SQL 查询引擎，三方言兼容）
  - 新增 REST 只读控制器端点（`/api/v1/associations/coverage`、`/api/v1/associations/query`）
  - MCP 新增 2 个只读工具：`get-association-coverage`、`query-association-links`
  - 扩展既有 MCP 工具 `get-item-detail`：对上述四类实体附带 `associations` 关联详情
- **明确不做**：
  - 不修改前端 UI 页面
  - 不新增数据库表或迁移脚本（零 schema 变更）
  - 不新增写入/修改关联的 MCP 工具（关联写入仍由业务面既有接口承担）

## 3. 关键设计决策

| # | 决策 | 选择 | 理由 |
|---|---|---|---|
| D1 | 查询实现路径 | **标量 SQL（`JdbcTemplate` + `DialectSqlEnv`）** | 四类实体均采用 JPA `JOINED` 继承；SQLite 下实体路径易触发 64 表 join 上限（`KNOWN_FAILURES`）。复用 `MetadataSearchService` 同款 `DialectSqlEnv`（`t(table)` + 方言分页）可天然适配 SQLite / SQL Server / 达梦，且 `COUNT`/多跳连接性能可控 |
| D2 | MCP 工具粒度 | **2 个语义级聚合工具 + 扩展 `get-item-detail`** | 延续 `add-mcp-server-support` D5 原则，用 `StandardAssociationType` 与查询模式参数化四类同构关联，避免工具数量膨胀 |
| D3 | 多跳一致性口径 | **针对 `DataElement` 比较 `DEC → CD` 集合与 `VD → CD` 集合** | 仅当 `DEC`、`VD` 均已关联且两侧均关联至少一个 `CD` 时比对概念域交集：`vdCd ∈ decCds` 为 `CONSISTENT`，无交集为 `MISMATCH`，任一跳缺失为 `INCOMPLETE_CHAIN` |
| D4 | `get-item-detail` 兼容性 | **向后兼容的 JSON 展开（保留全部既有字段 + 新增 `associations`）** | 既有 `MetadataSearchService.findDetailByAnyId` 保持不变；`GetItemDetailTool` 在四类实体时追加 `associations` 块，非四类实体保持原样 |

## 4. 详细设计

### 4.1 统一过滤条件与口径

所有统计与查询均以**受管条目**为主体（`administered_item ai JOIN registered_item ii ON ai.id = ii.id JOIN item i ON ii.item_id = i.id`），确保与 `search-metadata` 统计口径一致（例如 `DataElement` 总数与 `search-metadata(type="DataElement")` 一致）：

- 通用可选过滤参数：
  - `registrationStatus`：注册状态（如 `RECORDED`、`STANDARD`、`INCOMPLETE`）
  - `registrationAuthorityId`：注册机构 UUID
  - `namespaceId`：命名空间 UUID（经 `scoped_identifier` 关联）
  - `contextId`：上下文 UUID（经 `designation_context` / `definition_context` 关联，与 `MetadataSearchService` 一致）
  - `q`（仅明细查询）：关键词模糊匹配首选/任意指称、定义或作用域标识符

### 4.2 覆盖率统计（`get-association-coverage` / `GET /api/v1/associations/coverage`）

- **输入参数**：
  - `associationType`（可选）：`data-element-meaning` / `data-element-domain` / `data-element-concept-domain` / `value-domain-meaning`；缺省时一次返回全部 4 类
  - `registrationStatus`、`registrationAuthorityId`、`namespaceId`、`contextId`（可选过滤）
  - `groupBy`（可选）：支持 `registrationStatus`，返回按注册状态分组的统计明细
- **linked 判定口径**：
  - `DATA_ELEMENT_MEANING`：`de.data_element_concept_id IS NOT NULL`
  - `DATA_ELEMENT_DOMAIN`：`de.value_domain_id IS NOT NULL`
  - `VALUE_DOMAIN_MEANING`：`vd.conceptual_domain_id IS NOT NULL`
  - `DATA_ELEMENT_CONCEPT_DOMAIN`：`EXISTS (SELECT 1 FROM mdr.data_element_concept_domain rel WHERE rel.data_element_concept_id = dec.id)`
- **输出结构**（每类关联一条 `AssociationCoverageSummary`）：
  - `associationType`
  - `sourceType` / `targetType`
  - `totalCount`：满足过滤条件的源实体总数
  - `linkedCount`：已建立至少一条关联的数量
  - `unlinkedCount`：`totalCount - linkedCount`
  - `coverageRate`：覆盖率（`totalCount == 0 ? 0.0 : round(linkedCount * 1.0 / totalCount, 4)`）
  - `allLinked`：布尔值（`totalCount > 0 && unlinkedCount == 0`）
  - `groups`（当 `groupBy=registrationStatus` 时填充）：按状态拆分上述计数

### 4.3 复杂查询与明细钻取（`query-association-links` / `GET /api/v1/associations/query`）

- **输入参数**：
  - `mode`（默认 `ALL`）：
    - `ALL`：列出源实体及其已关联对端（如有）
    - `LINKED`：仅列出已建立关联的源实体
    - `UNLINKED`：仅列出未建立关联的源实体（如“找出未关联数据元概念的数据元”）
    - `BY_SOURCE`：按指定 `sourceId`（支持受管项 `id` 或内容链 `itemId`）查询关联目标
    - `BY_TARGET`：按指定 `targetId`（支持受管项 `id` 或内容链 `itemId`）反查所有引用该目标的源实体（如“使用某值域的所有数据元”）
    - `CD_MISMATCH`：多跳链路核查（固定以 `DataElement` 为主视角，核查 `DE → DEC → CD` 与 `DE → VD → CD`）
  - `associationType`：`mode` 非 `CD_MISMATCH` 时必填
  - `sourceId` / `targetId`：对应 `BY_SOURCE` / `BY_TARGET` 时必填
  - `consistencyFilter`（仅 `CD_MISMATCH` 生效，默认 `MISMATCH`）：`MISMATCH` / `INCOMPLETE_CHAIN` / `CONSISTENT` / `ALL`
  - `q`、`registrationStatus`、`registrationAuthorityId`、`namespaceId`、`contextId`
  - `page`（默认 `0`）、`size`（默认 `20`，上限 `100`）
- **输出结构**：
  - 分页 `PageResponse<AssociationLinkRow>`：
    - 源实体摘要：`id`（受管项 ID）、`itemId`（内容链 ID）、`itemType`、`itemLabel`、`identifier`、`version`、`registrationStatus`
    - 直接关联目标列表 `targets`：`List<AssociationTargetRef>`（`id`、`itemId`、`itemType`、`itemLabel`、`identifier`）
    - 多跳核查字段（`mode=CD_MISMATCH` 时填充）：`dataElementConcept`、`valueDomain`、`decConceptualDomains`、`vdConceptualDomain`、`consistencyStatus`（`CONSISTENT` / `MISMATCH` / `INCOMPLETE_CHAIN`）

### 4.4 扩展 `get-item-detail`

- `GetItemDetailTool` 注入 `AssociationAnalyticsService`。
- 调用 `searchService.findDetailByAnyId(id)` 得到 `AdministeredItemResponse` 后，若 `itemType` 属于 `DataElement`、`DataElementConcept`、`ValueDomain`、`ConceptualDomain` 之一：
  - 查询该条目在四类关联中的正向与反向直接关联（如 `DataElement` 返回 `dataElementConcept`、`valueDomain`；`ValueDomain` 返回 `conceptualDomain` 及引用计数 `referencingDataElementCount`；`DataElementConcept` 返回 `conceptualDomains` 及 `referencingDataElementCount`；`ConceptualDomain` 返回 `dataElementConceptCount` 与 `valueDomainCount`）。
  - 返回 `Map<String, Object>`（或专用扁平视图），保留 `AdministeredItemResponse` 全部原有顶层字段并新增 `associations` 字段，确保调用方零破坏升级。

### 4.5 安全、审计与错误语义

- 两个新 MCP 工具均为只读工具，自动受既有 `McpEndpointGuardFilter`（非回环 403、业务端口 404）+ `McpPortSecurityFilter`（个人版隐式管理员 / 团队版 Bearer JWT 有效身份、30 req/s 限流 429）+ `McpToolAuditService`（`logs/app-mcp.log`）约束。
- REST 端点沿用既有 `/api/v1/**` 认证规则（个人版放行，团队版需有效登录身份），统一返回 `ApiResponse<T>`。
- 参数校验失败（如未知 `associationType`、缺失 `sourceId`/`targetId`）统一抛出 `BusinessException(ApiCodes.VALIDATION_FAILED, ...)`，MCP 侧按 `[错误码] 中文消息` 透传。

## 5. 验证策略

- **单元测试**：`AssociationAnalyticsServiceTest`（SQL 方言形态、参数绑定、覆盖率与一致性状态判定、非法参数校验）、`MetadataReadToolsTest` 补充 `get-association-coverage` / `query-association-links` / `get-item-detail` 用例。
- **SQLite 集成测试**：构建真实种子数据（含已关联、未关联、`DEC↔CD` 多对多、多跳一致/不一致/断链数据元），验证统计计数、过滤分页与三状态判定准确无误。
- **REST & MCP 协议端到端冒烟**：在 `McpEndToEndSmokeTest` 中验证新工具的 `tools/list` 注册与 `tools/call` 真实响应，并在本机运行实例验证真实数据（例如确认 2212 个数据元的关联覆盖率）。
