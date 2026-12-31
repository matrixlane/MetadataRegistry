# Proposal: item-table-enum-header-filter

## Why

元数据项目（Item）各实体列表页（概念域、值域、数据元等）展示了「类型」「状态」等枚举值属性列，但目前仅支持关键词搜索、排序和分页，无法按这些枚举列筛选数据。共享表格 `DataTablePage` 未接入表头筛选事件，后端多数 Item 列表接口也不支持注册状态过滤（实测 `GET /api/v1/conceptual-domains?status=INCOMPLETE` 会忽略 `status` 并返回全部记录），用户无法快速找出特定类型或特定注册状态（如 `INCOMPLETE`，界面文案「不完整」）的数据行。

## What Changes

- 在共享表格组件 `DataTablePage.vue` 中增加服务端远程表头筛选能力：监听 Element Plus `filter-change`，以列 `column-key` 作为查询参数名，将非空多选值逗号拼接后合并进取数参数并重置到第 1 页；顶部「重置」按钮同步清空表头筛选 UI 与内部筛选状态且只发起一次查询。
- 后端新增共享过滤工具 `ItemListFilters`：解析逗号分隔的注册状态枚举集合（非法值返回 HTTP 400），并以 `AdministeredItem.registrationState.registrationStatus` 的相关 `EXISTS` 子查询构造 JPA `Specification`，避免展开 `Item` 继承树导致 SQLite 64 表连接超限。
- 11 个同构 Item 实体列表接口新增可选 `status` 查询参数（支持单值与逗号分隔多值，与 `q`、分页、排序及 `type` 以 AND 组合），并保留全部既有 `service.list(...)` 重载签名以向后兼容。
- 概念域与值域接口既有 `type` 参数扩展支持逗号分隔多值（列内多值 OR，含对既有 `ENUMERATED` 取值及单值语义的完全兼容）。
- 11 个列表页的枚举列接入表头筛选（统一使用 `column-key`、`filters`、不设置 `filter-method`，筛选项文案与表格单元格文案一致）：概念域（类型 + 状态）、值域（值域类型 + 数据类型 + 状态），以及数据元、数据元概念、对象类、特性、数据类型、数据类型方案、值含义、上下文、命名规范（状态）。
- **追加值域「数据类型」关联列表头筛选（2026-12-29 用户追问原因后明确指令「补上」）**：后端 `GET /api/v1/value-domains` 新增可选 `dataTypeId` 查询参数（单个或逗号分隔多个 UUID，列内多值 OR、与其他筛选 AND，非法 UUID 返回 400），直接按 `value_domain.data_type_id` 外键过滤；前端值域「数据类型」列（`prop="dataTypeLabel"`）使用 `column-key="dataTypeId"` 和从 `/data-types` 动态加载的 `:filters`（选项文字与单元格 `dataTypeLabel` 一致），复用 `DataTablePage` 既有远程筛选与重置机制。
- **表头筛选勾选 2 秒防抖自动应用（2026-12-29 用户明确指令）**：勾选或取消表头筛选复选框后无需再点「筛选」按钮——若 2 秒内没有发生新的筛选勾选变更，自动按当前已勾选条件执行服务端过滤并回到第 1 页；2 秒内连续变更只按最后一次结果应用一次；手动点击「筛选」或浮层「重置」仍立即生效并取消待执行计时（不重复请求）；点击顶部「重置」或离开页面同样取消未到期自动应用。该能力在 `DataTablePage` 统一实现，覆盖全部已接入表头筛选的列，后端无改动。
- **防抖等待期加载动画反馈（2026-12-29 用户指令）**：筛选勾选发生变更时立即在表格区域展示加载动画与提示文案（表明 2 秒无新变更后自动筛选），动画持续覆盖 2 秒倒计时与实际请求过程，直至最新结果写入表格后再平滑淡出；连续变更时动画不闪断，手动按钮/顶部重置与卸载等场景均不卡死或提前消失。
- 本期范围不包含注册项列表页（`AdministeredItemList`，已有顶部状态筛选）和工作空间页（`WorkspaceView`）；不修改 `registrationStatus.INCOMPLETE` 的全局中文文案（保持「不完整」）。

## Capabilities

### New Capabilities
- `item-table-enum-header-filter`: 定义元数据项目（Item）实体列表表格中具有枚举值的关键属性列（类型、注册状态）通过表头筛选控件进行服务端筛选的交互契约、请求参数契约、过滤组合与重置语义，以及首批 11 个同构列表页面的接入范围。

### Modified Capabilities
<!-- 无既有能力需求变更：registration-process 对注册项页状态过滤的要求保持不变；item-list-batch-operations 的批量选择与批量删除契约保持不变。 -->

## Impact

- **前端**：
  - 修改 `metadata-registry-ui/src/components/DataTablePage.vue`、`metadata-registry-ui/src/types/common.ts`。
  - 新增 `metadata-registry-ui/src/constants/registrationStatus.ts`（共享注册状态筛选选项构造）。
  - 修改 11 个列表视图：`ConceptualDomainList.vue`、`ValueDomainList.vue`、`DataElementList.vue`、`DataElementConceptList.vue`、`ObjectClassList.vue`、`PropertyList.vue`、`DataTypeList.vue`、`DataTypeSchemeList.vue`、`ValueMeaningList.vue`、`ContextList.vue`、`NamingConventionList.vue`（均在既有模板/脚本上做增量修改，保留工作区并行未提交改动）。
  - 补充 Vitest 单元/组件测试与 Playwright API/UI 冒烟脚本。
- **后端**（`metadata-registry-web`）：
  - 新增 `service/ItemListFilters.java` 及对应单元/SQLite 集成测试。
  - 修改上述 11 个实体对应的 Controller 与 Service（各新增可选 `status` 参数与新重载，保留旧 `list` 签名）；扩展 `ConceptualDomainService.byType` 与 `ValueDomainService.byType` 的逗号多值解析。
  - API 变更全部为新增可选查询参数，不传参数时请求与响应结构与现状完全一致（非 BREAKING）。
- **数据库与标准模型**：零表结构变更、零 Flyway 迁移脚本、零实体继承或 JPA 映射变更；仅只读查询过滤，不触碰受管链数据与 ISO/IEC 11179 元模型结构。
- **依赖与环境**：不新增任何第三方依赖；继续使用项目既有 Vue 3 / Element Plus 2.8.5 / Spring Boot / Spring Data JPA / SQLite 技术栈。
