## MODIFIED Requirements

### Requirement: 只读元数据访问工具

系统 MUST 提供 10 个只读工具：`search-metadata`（统一元数据搜索）、`get-item-detail`（条目详情含标识、版本、注册状态、指称与定义，且当条目为 `DataElement`、`DataElementConcept`、`ValueDomain` 或 `ConceptualDomain` 时附带 `associations` 关联详情）、`get-item-versions`（版本历史）、`browse-data-dictionary`（数据字典浏览）、`export-data-dictionary`（数据字典导出，仅 JSON/CSV 文本形态）、`get-mapping-network`（映射网络）、`get-mapping-impact`（映射影响面）、`get-registration-process`（注册流程规则与布局）、`get-association-coverage`（核心四实体关联覆盖率统计）与 `query-association-links`（关联明细钻取与多跳一致性核查）。搜索、浏览与关联钻取工具 MUST 支持分页参数（默认第 0 页、每页 20 条，每页上限 100）。搜索结果 MUST 与业务面统一搜索语义一致：支持关键词、实体类型过滤（限定既有类型白名单）、注册状态过滤、上下文与命名空间限定、精确标识符匹配。条目详情 MUST 返回受管链完整视图（标识、版本、注册状态）与内容链字段（指称、定义）。

#### Scenario: 关键词搜索返回分页结果
- **WHEN** 客户端调用 `search-metadata` 传入关键词与分页参数
- **THEN** 返回与业务面统一搜索一致的分页条目列表，包含标识、指称、注册状态

#### Scenario: 类型过滤超出白名单
- **WHEN** 客户端调用 `search-metadata` 传入类型白名单之外的实体类型
- **THEN** 该类型过滤条件 MUST NOT 产生匹配结果（等效空结果），MUST NOT 返回白名单外类型的数据

#### Scenario: 数据字典导出返回文本
- **WHEN** 客户端调用 `export-data-dictionary` 指定 JSON 或 CSV 格式
- **THEN** 返回对应格式的数据字典文本内容；MUST NOT 返回二进制文件流

#### Scenario: 经 MCP 统计四类核心关联覆盖率
- **WHEN** 客户端调用 `get-association-coverage` 查询 `data-element-meaning` 或全部四类关联
- **THEN** 返回与业务面一致的 `totalCount`、`linkedCount`、`unlinkedCount`、`coverageRate` 与 `allLinked`

#### Scenario: 经 MCP 钻取未关联或多跳不一致条目
- **WHEN** 客户端调用 `query-association-links` 传入 `mode=UNLINKED` 或 `mode=CD_MISMATCH`
- **THEN** 返回分页明细列表及关联目标或两侧概念域比对结果

#### Scenario: 四类核心实体条目详情附带关联视图
- **WHEN** 客户端调用 `get-item-detail` 查询一个 `DataElement` 条目
- **THEN** 除保留全部既有受管链字段外，响应中 MUST 附带 `associations` 字段展示其关联的数据元概念与值域摘要
