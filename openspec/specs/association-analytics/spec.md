# association-analytics Specification

## Purpose
`association-analytics` 定义面向 ISO/IEC 11179-31 核心四实体（数据元、数据元概念、概念域、值域）四类标准关联的覆盖率统计、复杂条件明细钻取与跨多跳概念域一致性核查能力。

## Requirements

### Requirement: 四类核心关联覆盖率统计

系统 MUST 支持针对 `data-element-meaning`、`data-element-domain`、`data-element-concept-domain`、`value-domain-meaning` 四类标准关联统计受管条目覆盖率，返回 `totalCount`、`linkedCount`、`unlinkedCount`、`coverageRate` 与 `allLinked`。系统 MUST 支持按单个关联类型或一次统计全部四类，并支持按 `registrationStatus`、`registrationAuthorityId`、`namespaceId`、`contextId` 过滤以及按 `registrationStatus` 分组汇总。

#### Scenario: 统计全部数据元的数据元概念关联覆盖率
- **WHEN** 调用方请求 `data-element-meaning` 的覆盖率统计且不传过滤条件
- **THEN** 返回全库受管 `DataElement` 的总数、已关联 `DataElementConcept` 的数量、未关联数量、覆盖率及 `allLinked` 布尔结果

#### Scenario: 按注册状态分组统计
- **WHEN** 调用方请求覆盖率统计并传入 `groupBy=registrationStatus`
- **THEN** 除总体汇总外，返回按各注册状态拆分的 `totalCount`、`linkedCount`、`unlinkedCount` 与 `coverageRate`

### Requirement: 关联明细钻取与多跳一致性核查

系统 MUST 支持分页查询四类关联的明细（默认 `page=0, size=20`，`size` 上限 `100`），支持 `ALL`、`LINKED`、`UNLINKED`、`BY_SOURCE`、`BY_TARGET` 与 `CD_MISMATCH` 六种模式，并支持关键词 `q` 及 `registrationStatus`、`registrationAuthorityId`、`namespaceId`、`contextId` 过滤。在 `CD_MISMATCH` 模式下，系统 MUST 核查 `DataElement` 经 `DEC → CD` 集合与经 `VD → CD` 到达的概念域，判定为 `CONSISTENT`、`MISMATCH` 或 `INCOMPLETE_CHAIN`。

#### Scenario: 钻取未关联数据元概念的数据元
- **WHEN** 调用方以 `associationType=data-element-meaning`、`mode=UNLINKED` 发起分页查询
- **THEN** 仅返回未关联 `DataElementConcept` 的受管 `DataElement` 分页列表

#### Scenario: 按值域反查引用数据元
- **WHEN** 调用方以 `associationType=data-element-domain`、`mode=BY_TARGET` 并传入值域 UUID 发起查询
- **THEN** 返回所有关联该值域的受管 `DataElement` 分页列表

#### Scenario: 多跳概念域一致性核查
- **WHEN** 调用方以 `mode=CD_MISMATCH` 发起查询
- **THEN** 系统比对每个受管 `DataElement` 经 `DEC → CD` 与经 `VD → CD` 到达的概念域集合，按 `consistencyFilter` 返回对应状态条目及两侧概念域详情

### Requirement: 参数校验与错误语义

当传入未知的 `associationType`、`mode`、`consistencyFilter` 或在 `BY_SOURCE`/`BY_TARGET` 模式缺失对应 UUID 时，系统 MUST 拒绝请求并返回参数校验错误（`VALIDATION_FAILED`）。

#### Scenario: BY_TARGET 模式缺失 targetId
- **WHEN** 调用方传入 `mode=BY_TARGET` 但未提供 `targetId`
- **THEN** 系统拒绝请求并返回参数校验错误
