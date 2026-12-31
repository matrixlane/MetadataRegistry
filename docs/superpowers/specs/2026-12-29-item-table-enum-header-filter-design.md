# 元数据项目实体表格枚举列表头筛选设计稿

- 日期：2026-12-29
- 状态：已确认（2026-12-29 用户确认方案 A，采用默认 11 个同构 Item 实体列表范围，不追加注册项/工作空间页；`INCOMPLETE` 筛选项沿用「不完整」文案）
- 流程：`superpowers-openspec-superpowers-workflow` 第 4 步产物（已获用户确认），进入 OpenSpec 产物与 TDD 实现
- OpenSpec 变更名：`item-table-enum-header-filter`

## 1. 背景与现状核实

用户诉求：元数据项目（Item）实体表格中具有枚举值的关键属性列（例如「类型」「状态」）支持点击表头选择筛选值来筛选数据，例如筛出状态为「未完成」的数据行。

代码与实机核实结果：

1. **共享表格组件**：绝大多数 Item 实体列表页共用 `metadata-registry-ui/src/components/DataTablePage.vue`（内部为 Element Plus `el-table`）。当前已实现服务端分页（`page`/`size`）、关键词 `q`、服务端排序 `sort`（`@sort-change`），未接入 `@filter-change`。
2. **「类型」枚举列现状**：
   - 概念域 `ConceptualDomainList.vue`：`prop="type" label="类型"`，取值为 `DESCRIBED`（描述型）/ `LOCAL_ENUMERATED`（本地枚举型）/ `REFERENCE_ENUMERATED`（引用枚举型）。
   - 值域 `ValueDomainList.vue`：`prop="type" label="值域类型"`，取值同上。
   - 工作空间 `WorkspaceView.vue`：`itemType`（列名「类型」，混合 Item 类型，含子类归一映射）。
3. **「状态」枚举列现状**（展示 `registrationStatus`，i18n 键 `registrationStatus.<CODE>`）：
   - 列名直接为「状态」且有 `prop="meta.registrationStatus"` 的 9 个页面：概念域、值域、数据元、数据元概念、对象类、特性、数据类型、数据类型方案、值含义。
   - 同样显示注册状态但列上未写 `prop` 的 2 个页面：上下文 `ContextList.vue`（`label="状态"`）、命名规范 `NamingConventionList.vue`（`:label="$t('common.status')"`）。
   - 特殊页面（本设计默认不改动，见范围选项）：注册项 `AdministeredItemList.vue`（`prop="registrationStatus" label="状态"`，顶部已有 `data-test="status-filter"` 下拉筛选）、工作空间（`registrationStatus` / `administrativeStatus`）、项目映射 `ItemMappingList.vue`、数据字典浏览页 `BrowserView.vue`（自绘表格且已有顶部类型/状态筛选）。
4. **后端列表接口实测**（本机个人版 `http://localhost:18001`，2026-12-29）：
   - `GET /api/v1/conceptual-domains?size=1&type=LOCAL_ENUMERATED` → `totalElements=428`，返回行 `type` 均为 `LOCAL_ENUMERATED`（`type` 过滤已生效）。
   - `GET /api/v1/conceptual-domains?size=1&status=INCOMPLETE` → `totalElements=511`（全量），首行状态为 `STANDARD`（`status` 参数被静默忽略）。
   - 同构的 11 个 Item 实体列表接口（概念域、值域、数据元、数据元概念、对象类、特性、数据类型、数据类型方案、值含义、上下文、命名规范）均为 `service.list(keyword[, type], pageable)` + `ItemListSorts.findAll(repository, spec, pageable)` 模式，目前均不支持按注册状态过滤。
5. **「未完成」文案核实**：前端 `zh-CN.json` 中 `registrationStatus.INCOMPLETE` 当前文案为 **「不完整」**；全代码库不存在显示为「未完成」的状态枚举值。`RegistrationStatus` 合法枚举共 10 个：`INCOMPLETE`、`CANDIDATE`、`RECORDED`、`QUALIFIED`、`STANDARD`、`PREFERRED_STANDARD`、`SUPERSEDED`、`RETIRED`、`HISTORICAL`、`APPLICATION`。
   - 本设计默认：筛选下拉中的选项文案与表格单元格显示文案保持一致（`INCOMPLETE` 显示为「不完整」），**不擅自修改全局状态术语**。若您说的「未完成」是指某个其他字段，或希望把界面标签改为「未完成」，请在确认设计时指出。
6. **Element Plus 2.8.5 源码行为核实**：
   - `execFilter` 仅在列配置了 `filterMethod` 时才对当前页数据做本地过滤；**不设置 `filter-method`** 即不改动当前页数据，仅通过 `@filter-change` 抛出选择结果，适合远程服务端筛选。
   - `filter-change` 回调对象的键为 `col.columnKey || col.id`。因此列上显式写 `column-key="status"` / `column-key="type"`，回调键名就与后端查询参数名一一对应。
   - `tableRef.clearFilter()` 内部以 `silent: true` 提交，**不会**触发 `filter-change` 事件；因此在 `handleReset` 中手动清空内部筛选状态并调用 `clearFilter()` 后自行 `fetchData()`，不会引发重复请求。

## 2. 方案对比

### 方案 A（推荐）：通用远程表头筛选机制 + 11 个同构 Item 实体列表统一接入

- 在 `DataTablePage` 中实现一次通用的远程表头筛选（监听 `filter-change`、逗号拼接多值、重置页码、顶部重置联动清空）。
- 新建后端共享过滤工具 `ItemListFilters` 构造 `registrationStatus` 子查询 `Specification`，11 个同构 Item 实体列表接口统一新增可选 `status` 查询参数；概念域/值域 `type` 参数扩展支持逗号分隔多值（保留原单值及 `ENUMERATED` 兼容）。
- 11 个页面统一接入：
  - 概念域（类型 `type` + 状态 `status`）
  - 值域（值域类型 `type` + 状态 `status`）
  - 数据元、数据元概念、对象类、特性、数据类型、数据类型方案、值含义、上下文、命名规范（状态 `status`）
- 优点：一次覆盖用户所述「元数据项目实体表格」的同类枚举属性；交互与参数口径完全一致；后端全是同一模式，TDD 与回归成本低；不触碰已有顶部状态筛选的注册项页和逻辑特殊的工作空间页。
- 代价：涉及 11 个 Controller、11 个 Service（均为增加可选参数与重载）、11 个 Vue 列表页及共享组件，文件数量较多但每处改动小且高度同构。

### 方案 B：通用机制 + 仅概念域（或概念域 + 值域）试点

- `DataTablePage` 同样做成通用能力，但本期后端和页面只接入概念域（「类型」+「状态」，也可顺带值域「值域类型」+「状态」）。
- 优点：改动面最小、最快看到实际效果，验证后其他页面按同一模板推广。
- 缺点：其他 Item 实体列表的状态列暂时没有表头筛选，需要后续追加多轮小改动。

### 方案 C：纯前端当前页筛选（不推荐）

- 只在 `el-table-column` 加 `filters` 和 `:filter-method`，用 Element Plus 内置本地过滤，不改后端。
- 致命缺点：分页数据来自服务端（默认每页 20 条），`filter-method` 只能过滤**当前页已加载的 20 行**，跨页符合条件的数据全部漏掉，分页器 `total` 与页数也不变（例如全库有 80 条未完成，当前页只有 2 条时就只显示 2 条且分页器仍显示总数 511）。不符合「筛选数据」语义，故不推荐。

### 可选追加范围（需用户在确认时明确勾选才纳入）

- 注册项 `/administered-items`：已有顶部 `status-filter` 下拉且后端支持单值 `status`。如纳入，建议同时扩展 `status` 支持逗号多值，并将表头筛选与顶部下拉双向同步（保留 `data-test="status-filter"` 兼容现有测试与 E2E）。
- 工作空间 `/workspace`：包含「类型 `itemType`」「注册状态 `registrationStatus`」「管理状态 `administrativeStatus`」三列枚举；需扩展 `/workspace/items` 过滤参数及 `itemType` 子类归一映射，且 `WorkspaceService.java` 当前有并行未提交改动，纳入时需小心增量合并。

## 3. 推荐方案（方案 A）详细设计

### 3.1 交互与视觉设计

- 对支持筛选的枚举列，在 `el-table-column` 上配置：
  - `column-key`：后端查询参数名（`status` 或 `type`）；
  - `:filters="..."`：`{ text, value }` 数组，**不设 `filter-method`**（确保走服务端过滤）；
  - `filter-multiple`：保持 Element Plus 默认 `true`（支持同时勾选多个枚举值，例如同时勾选「不完整」和「候选」）。
- 表头右侧出现 Element Plus 原生漏斗图标；点击漏斗图标弹出筛选浮层：
  - 复选框列表展示选项（文案与表格单元格一致）；
  - 勾选后点击「筛选」按钮提交并关闭浮层，表头漏斗图标进入激活高亮态；
  - 点击浮层内「重置」清空**该列**筛选并重新查询（其他列已选筛选保持生效）；
  - 点击页面顶部搜索栏的「重置」按钮：清空关键词 `q`、排序 `sort`、**全部列的表头筛选**，页码回到第 1 页，仅发起一次请求。
- 筛选、关键词、排序、分页之间的组合规则：
  - 任意表头筛选变更：页码重置为第 1 页（`query.page = 1`，发给后端 `page=0`），保留其他列筛选、`q` 和 `sort`；
  - 翻页、修改每页条数、切换排序：保留当前所有已生效筛选条件；
  - 表格行多选（若该页开启）：筛选变化重新拉取数据后按既有行为刷新选中状态，不跨页累积误选（与既有批量操作语义一致）。
- 筛选浮层与状态文案：仅复用现有 `registrationStatus.*` 与既有类型标签（如「描述型」「本地枚举型」「引用枚举型」），**不新增标准条款解释性 tooltip**，不涉及标准原文表述扩写。

### 3.2 前端 `DataTablePage` 改动

文件：`metadata-registry-ui/src/components/DataTablePage.vue`

1. 模板 `<el-table>` 增加 `@filter-change="handleFilterChange"`。
2. 新增内部状态 `columnFilters = reactive<Record<string, string>>({})`，只保存非空筛选（值已拼接为逗号分隔字符串）。
3. `handleFilterChange(filters: Record<string, unknown[]>)`：
   - 遍历回调键值：值为非空数组时写入 `columnFilters[key] = values.map(String).join(',')`，为空数组时删除该键；
   - `query.page = 1`；
   - 调用 `fetchData()`，并向父组件 `emit('filter-change', { ...columnFilters })`（便于将来需要联动外部控件的页面订阅；本次 11 个页面无需额外写 `fetchFn` 包装）。
4. `fetchData()` 请求参数合并：
   - 传递 `{ ...query, ...columnFilters, page: query.page - 1 }`（`columnFilters` 中只含非空字符串值，axios 原样序列化为 `status=INCOMPLETE%2CRECORDED` 等标准 query 参数，不会出现 `status[]=` 形式）。
5. `handleReset()`：
   - 清空 `columnFilters` 全部键；
   - 调用 `tableRef.value?.clearFilter()`（无参形式清空全部列表头 UI 勾选与漏斗高亮；已核实其 `silent: true` 不会回抛 `filter-change`）；
   - 保留既有 `query.page = 1; query.q = undefined; query.sort = undefined;` 逻辑并调用一次 `fetchData()`。
   - 同时调用 `tableRef.value?.clearSort()`？——既有 `handleReset` 只清了 `query.sort` 未清表头排序箭头 UI；顺手补 `clearSort()` 也会因 `silent: true` 不触发 `sort-change`，可一并修正重置箭头残留（属同一重置一致性小改进，纳入单测断言）。
6. 类型补充：`PageQuery`（`metadata-registry-ui/src/types/common.ts`）增加索引或可选字段（`type?: string`，`status?: string` 已存在，补充注释说明支持逗号分隔多值），避免 TS 类型报错。

### 3.3 各列表页列配置模式

以概念域为例（其余页面同构）：

- 类型列：`<el-table-column prop="type" column-key="type" label="类型" width="140" :filters="typeFilters">`，`typeFilters` 为 `computed(() => [{ text: '描述型', value: 'DESCRIBED' }, { text: '本地枚举型', value: 'LOCAL_ENUMERATED' }, { text: '引用枚举型', value: 'REFERENCE_ENUMERATED' }])`（复用 `typeLabel` 保证文案一致）。
  - 值域类型列同理，`column-key="type"`，选项 `text` 复用其 `typeLabel`。
- 状态列：`<el-table-column prop="meta.registrationStatus" column-key="status" label="状态" width="120" :filters="statusFilters">`（命名规范与上下文补 `column-key="status"`，上下文补 `prop="meta.registrationStatus"`，命名规范 `prop` 可补 `meta.registrationStatus` 以便语义一致）。
- 各页 `statusFilters` 统一使用 10 个 `RegistrationStatus` 常量值生成 `{ text: t('registrationStatus.' + s), value: s }`。
  - 为避免 11 个文件复制常量数组与 `computed`，在前端新建小工具/常量模块 `metadata-registry-ui/src/constants/registrationStatus.ts`（导出 `REGISTRATION_STATUS_VALUES` 与 `useRegistrationStatusFilters()` 或纯函数 `buildRegistrationStatusFilters(t)`），各页一行调用。

### 3.4 后端接口参数契约

对 11 个同构列表端点新增可选查询参数：

- `status`（`String`，可选）：
  - 支持单值 `status=INCOMPLETE` 与逗号分隔多值 `status=INCOMPLETE,RECORDED`（也兼容重复参数 `status=A&status=B` 由 Spring 合并为逗号串的情况——以 `String` 接收时重复参数 Spring 默认只取第一个，因此前端固定使用逗号拼接单参数，文档明确 `status` 为逗号分隔单参数即可；更稳妥做法是在 Controller 用 `@RequestParam(required=false) String status` 并说明支持逗号分隔）。
  - 空串或纯空白视为未筛选。
  - 各段 `trim`、转大写（容忍小写输入，如 `incomplete` → `INCOMPLETE`）、去重；非法枚举值抛出 `IllegalArgumentException("无效的注册状态: " + token)`，由既有 `GlobalExceptionHandler.handleIllegalArgument` 统一返回 HTTP 400 + `ApiCodes.BAD_REQUEST`（已核实存在该处理器）。
- `type`（仅概念域、值域已有）：
  - 保留原参数名 `type`（`String`）不变；内部解析扩展为支持逗号分隔多个类型码（如 `type=DESCRIBED,LOCAL_ENUMERATED`），多值之间按 **OR** 匹配（同一列内多选是 OR），再与 `status`、`q` 按 **AND** 组合。
  - 完全保留原有 `ENUMERATED`（= 本地枚举 + 引用枚举任一）和单值 `DESCRIBED` / `LOCAL_ENUMERATED` / `REFERENCE_ENUMERATED` 语义；未知 `type` 段沿用既有 `byType` 忽略未知值的行为（若全部段均无法识别则不加 `type` 谓词，与现有一致，避免破坏调用方）。

### 3.5 后端过滤实现（安全规避 SQLite 连接上限与继承代理）

新建工具类 `metadata-registry-web/src/main/java/io/github/matrixlane/metadataregistry/web/service/ItemListFilters.java`：

1. `public static List<RegistrationStatus> parseRegistrationStatuses(String raw)`：
   - 解析、trim、大写、去空白、去重；空输入返回 `List.of()`；非法值抛 `IllegalArgumentException`。
2. `public static <T extends Item> Specification<T> byRegistrationStatuses(Collection<RegistrationStatus> statuses)`：
   - `statuses` 为空时返回 `null`（调用方不拼接该条件）；
   - 非空时返回 `(root, query, cb) -> { Subquery<UUID> sq = query.subquery(UUID.class); Root<AdministeredItem> ai = sq.from(AdministeredItem.class); sq.select(ai.get("item").get("id")).where(cb.and(cb.equal(ai.get("item").get("id"), root.get("id")), ai.get("registrationState").get("registrationStatus").in(statuses))); return cb.exists(sq); }`。
   - **为什么不直接 join**：`Item` 是 30+ 子类的 `JOINED` 继承根，直接 `root.join(...)` 关联受管链容易触发继承展开与 `identifiedItem` 级联 join，引发 SQLite「at most 64 tables in a join」。采用 `EXISTS` 相关子查询且不 join 主查询表：子查询内 `AdministeredItem` 只涉及 `administered_item` / `registered_item`（`IdentifiedItem` 已是 `@MappedSuperclass`，物理表已取消；通过 `item_id` 外键比较，无需初始化 `Item` 实体）与 `registration_state`（共 3 张表），主查询 SQL 表数零增加，对 SQL Server、SQLite、达梦三种方言均为标准 JPQL Criteria 语法。
   - 语义说明：无 `AdministeredItem` 或 `RegistrationState` 的未受管条目没有注册状态；`status` 为空时它们照常出现在列表中，一旦指定状态筛选则不会命中（与表格中其状态显示 `-` 一致，不出现「筛某状态却混入无状态行」）。
3. 类型多值扩展：扩展 `ConceptualDomainService.byType(String)` 与 `ValueDomainService.byType(String)` 的内部实现（Java 方法签名保持 `String` 不变）：
   - 先按逗号拆分为多个 token；若只有单个 token，走原有 switch 分支（保持 100% 原行为）；
   - 若多个 token，将每个 token 的 `Specification`（复用单 token 逻辑，含 `ENUMERATED` 展开）用 `cb.or(...)` 合并成一个谓词。
4. Service 重载兼容（保护既有直接调用 `service.list(...)` 的测试与代码）：
   - 已核实 `ItemKeywordIdentifierSearchIntegrationTest` 直接调用 `valueDomainService.list(String, String, Pageable)` 与 `dataElementService.list(String, Pageable)`。
   - 因此**保留全部既有签名并委托给新重载**：
     - 普通服务保留 `list(String keyword, Pageable pageable)` → 委托 `list(String keyword, String status, Pageable pageable)`；
     - CD/VD 保留 `list(String keyword, String type, Pageable pageable)` → 委托 `list(String keyword, String type, String status, Pageable pageable)`；
     - `status` 的解析放在 Controller（`ItemListFilters.parseRegistrationStatuses` 返回 `List<RegistrationStatus>`）传给 Service 新重载，让 Service 参数类型安全；**Controller 在解析结果为空时调用既有旧重载**（非空时调新重载），这样既能命中旧执行路径，也能继续命中 `NamingConventionControllerTest` 中 `when(service.list(any(), any()))` 的二参 Mockito stub（该测试已核实存在，且 `NamingConventionServiceTest` 直接调 2 参 `service.list`）。Controller 方法新增 `@RequestParam(required=false) String status` 参数（已 Grep 核实这 11 个 Controller 均无 Java 直接调用 `controller.list(...)` 的代码）。
5. 查询组合顺序（各 Service 内一致）：
   - `spec = byKeyword(keyword)` → AND `byType(type)`（仅 CD/VD）→ AND `byRegistrationStatuses(statuses)` → `ItemListSorts.findAll(repository, spec, pageable)`（保持 `meta.identifier` / `meta.label` 虚拟排序兼容）→ 原有 `preloadItemMeta` / 关联标签预取组装 DTO 逻辑完全不变。

### 3.6 数据模型与 Schema 影响

- 零数据库表结构变更、零 Flyway 迁移脚本、零实体继承变更、零 JPA 映射变更。
- 不新增写入端点，不修改任何现有 API 的响应 DTO 结构；未传新参数时请求结果与现状完全一致（向后兼容）。
- 不涉及 ISO/IEC 11179 元模型结构变动（仅查询过滤），`mdr` / `ext` schema 分层规则与正交链规则不受影响（过滤只读取既有受管链状态，不创建或修补链条）。

### 3.7 工作区并行改动保护

- 当前工作区存在大量并行未提交改动（例如各列表页尾部的 `useAutoOpenEdit` 引入、`zh-CN.json` 等）。实现时：
  - 全程使用精确上下文的增量 Edit，不执行 `git checkout` / `git restore` / `git reset`，不用旧版本整文件覆盖；
  - 本次改动点（模板顶部 `el-table-column` 属性、import 区、列筛选常量定义）与并行 `useAutoOpenEdit`（文件末尾）不重叠；
  - 不执行 git commit（除非用户明确要求）；提交前必须运行 `gitnexus detect_changes`。
- 构建与运行隔离：验证期间使用 `scratch/` 下独立 SQLite 副本库 + 独立后端端口（非 18001）+ 独立前端 dev/预览实例验证，不中断用户正在使用的 `18001` 实例；前端构建产物同步到 `metadata-registry-web/src/main/resources/static` 前先确认当前运行实例的静态资源加载方式（jar 内嵌则不受影响），避免干扰用户当前会话。

## 4. 测试与验证计划（TDD）

### 4.1 后端单元与集成测试（先红后绿）

1. `ItemListFiltersTest`（新增纯单元测试）：
   - `parseRegistrationStatuses`：单值、多值逗号分隔、首尾空格、小写归一、去重、空/空白返回空集、非法枚举值抛 `IllegalArgumentException`。
2. `ItemListStatusFilterIntegrationTest`（新增 SQLite 集成测试，参考 `ItemKeywordIdentifierSearchIntegrationTest` 的 `@SpringBootTest` + 独立 SQLite 测试库模式）：
   - 构造已知状态的 `ConceptualDomain` / `DataElement` 条目（通过既有 `ItemAdministrationService` 建立完整受管链，遵循 AGENTS 正交链闭环规则，禁止裸 SQL 半截链）及至少 1 个无受管链条目；
   - 单状态过滤（如 `INCOMPLETE`）：断言返回行 `meta.registrationStatus` 全部为 `INCOMPLETE`，且 `totalElements` 等于预期命中数（而非全量数）；
   - 多状态过滤（`INCOMPLETE,RECORDED`）：断言命中两者并集；
   - 状态 + 关键词 `q` + 类型 `type` 组合：断言同时满足所有条件；
   - 分页跨页验证：命中小于每页条数边界与跨页边界（如 size=1 第 2 页）均正确，`totalElements` 始终为筛选后总数；
   - 未传 `status`：返回结果与不传时完全一致（含无受管链条目）；
   - 非法 `status`：Controller MockMvc 断言返回 400 与 `code=BAD_REQUEST`；
   - `type` 多值（`DESCRIBED,LOCAL_ENUMERATED`）与兼容值 `ENUMERATED` 断言正确；
   - 确认全程无 SQLite `at most 64 tables` 异常。
3. 既有回归测试：运行上述 11 个 Service/Controller 相关既有测试 + `ItemKeywordIdentifierSearchIntegrationTest` + `ItemListSorts` 相关测试，确保零新增失败。

### 4.2 前端 Vitest（先红后绿）

1. `DataTablePage.spec.ts` 增补：
   - 列配置 `filters` 无 `filter-method` 时，触发 `el-table` 的 `filter-change`（如 `{ status: ['INCOMPLETE'] }`）→ `fetchFn` 收到 `status: 'INCOMPLETE'` 且 `page: 0`（回到第 1 页）；
   - 多值 `{ status: ['INCOMPLETE', 'RECORDED'] }` → `status: 'INCOMPLETE,RECORDED'`；
   - 多列同时筛选（`status` + `type`）+ 关键词 → 参数全部携带；
   - 取消全部勾选（空数组）→ 请求参数不再包含该 key；
   - 顶部「重置」按钮：调用 `clearFilter` 清空表头 UI、清空关键词与排序、仅发起一次请求且参数不含任何筛选 key；
   - 未接筛选的既有列与页面行为不变（现有批量删除、自定义批量条用例全绿）。
2. 新增/扩展列表页测试（至少覆盖概念域 `ConceptualDomainList.spec.ts` 新增，及数据元/命名规范抽查）：
   - 类型列与状态列具备正确 `column-key`、`:filters` 选项值和 `text`，且未设置 `filter-method`。

### 4.3 冒烟测试与实际页面验证（AGENTS 强制步骤）

1. **OpenSpec 严格校验**：`openspec validate item-table-enum-header-filter --strict`。
2. **Playwright API 冒烟**（个人版副本库 + 隔离端口实例，免登录直接请求）：
   - 直接请求概念域、数据元列表 `?status=INCOMPLETE`，断言每条返回数据状态为 `INCOMPLETE` 且 `totalElements` 与全量中实际数量一致（不硬编码环境数据行数，先查全量统计再比对筛选结果）；
   - 验证多值 `status` 与 `type` 组合、重置（不带 `status`）后恢复全量。
3. **Playwright UI 冒烟**（个人版免登录，隔离实例）：
   - 打开 `/conceptual-domains`，点击「状态」表头筛选触发器 → 勾选状态值（`INCOMPLETE` 对应的显示文案，默认「不完整」）→ 点击「筛选」；
   - 断言表格可见数据行的状态标签全部为该状态、分页总数更新、请求 URL 带 `status=INCOMPLETE`；
   - 再叠加「类型」筛选，验证交集结果；点击浮层内「重置」与页面顶部「重置」，验证恢复。
4. **内置浏览器实际验证**（前端变更强制要求，`mcp__desktop_browser__run`）：
   - 打开实际页面，截图检查表头漏斗图标位置、筛选浮层布局（复选框不折行错位、按钮可见）、筛选后表格与分页器展示、多列筛选并存高亮及重置交互，记录测试路径与截图/实际结果。
5. **GitNexus 影响与变更检查**（索引已于设计前刷新至当前工作区）：
   - 编辑每个共享函数/方法前对其符号运行 `impact(direction="upstream")`；若出现 HIGH/CRITICAL 风险，先向用户报告再继续；`UNKNOWN` 必须用文本搜索核实调用方；
   - 完成前运行 `detect_changes(scope="all")`，确认无 `partial`/`truncated`（工作区存在并行改动，将单独核对本变更涉及符号与流程）。
6. **文档同步**：检查 `README.md` 与 `docs/architecture/ARCHITECTURE.md` 是否有涉及列表筛选能力的描述需要同步（`README.md` 当前有并行未提交改动，只做增量修改）；代码审查完成后按项目规则汇报并等待 `continue-archive` 再执行 OpenSpec 归档。

## 5. 用户确认记录

- 2026-12-29 用户回复「方案 A」，确认采用方案 A（`DataTablePage` 通用远程表头筛选 + 11 个同构 Item 实体列表统一接入）。
- 未勾选可选追加范围（注册项页、工作空间不纳入本期）。
- 「未完成」示例对应注册状态 `INCOMPLETE`，筛选选项文案与表格单元格保持一致（中文显示「不完整」），不修改全局状态标签。


---

## 6. 补充确认：值域「数据类型」关联列表头筛选（2026-12-29）

- 用户追问「值域的数据类型，为什么没有作为筛选条件？」。经核查并向用户说明：值域「类型」相关的列有两列——「值域类型」（`type` 枚举）与「数据类型」（`dataTypeLabel` 关联 `DataType` 项目的外键标签）。方案 A 把「类型」落在了固定枚举列，未覆盖关联引用列。
- 用户明确回复「补上」，确认在归档前并入本变更，技术方案与解释时一致：
  - 后端 `GET /api/v1/value-domains` 新增可选 `dataTypeId`（单个或逗号分隔多个 UUID），非法 UUID 抛 `IllegalArgumentException` 由全局处理器返回 HTTP 400（`code=400`）；新增 `ValueDomainService.list(keyword, type, statuses, dataTypeIds, pageable)` 5 参重载，旧重载全部保留委托；过滤谓词直接用 `root.get("dataType").get("id").in(ids)` 命中 `data_type_id` 外键列，不 join `data_type` 表。
  - 前端值域「数据类型」列加 `column-key="dataTypeId"` 与动态 `:filters="dataTypeFilters"`（不设 `filter-method`）；`onMounted` 经 `dataTypeApi.list` 分页拉全数据类型生成 `{ text: label, value: id }`，已实测 `label` 与 `dataTypeLabel` 一致。复用 `DataTablePage` 多选/重置/翻页/关键词组合逻辑，`DataTablePage` 本身无需改动。
  - OpenSpec `proposal.md`、`spec.md`、`design.md`、`tasks.md` 同步增量补充，严格校验通过后按 TDD 实现并补做回归、隔离 Playwright API/UI 与内置浏览器验证、独立复审。


---

## 8. 表头筛选交互改进：勾选变更 2 秒防抖自动应用（2026-12-29 用户明确指令）

- 用户反馈：勾选筛选条件后还要点击「筛选」按钮才生效，很多用户没意识到要点按钮；明确指定交互为「如果 2 秒内没有发生新的变更筛选操作，就立即应用当前筛选条件进行过滤」。
- 方案（纯前端，仅在共享 `DataTablePage.vue` 实现一次，所有已接入 `type`/`status`/`dataTypeId` 表头筛选的列统一生效；后端 Java 逻辑零改动（为使 jar 直连静态资源同步，实际随包做了 `package -DskipTests` 受控重打包并重启一次））：
  1. **监听勾选变更**：Element Plus 筛选浮层 teleport 到 `document.body`（`.el-table-filter`），勾选 `el-checkbox` 时不发 `filter-change`（仅改 `column.filteredValue` 与原生 `change` 事件）。因此在 `onMounted` 于 `document` 注册冒泡阶段 `change` 监听（`onBeforeUnmount` 移除并清理计时器），仅处理 `input[type="checkbox"]` 且位于 `.el-table-filter` 内的事件。
  2. **归属隔离（多表格安全）**：用触发按钮 `aria-controls` ↔ 弹层 `id` 精确匹配（已在真实 Chrome DOM 核实 `aria-controls="el-id-..."` 等于 `.el-popper.el-table-filter` 的 `id`），且触发按钮必须位于本组件 `tableRef` 根元素内（`.el-table__header-wrapper`），确保页面上多个 `DataTablePage` 互不串扰。
  3. **参数映射**：由触发按钮所在的 `th` 在本表列配置（`tableRef` 暴露的列上下文，`id` 对应 `th` class）解析出 `columnKey || id`（即 `status`/`type`/`dataTypeId`）；选中值直接读取该弹层内 `input.el-checkbox__original.checked === true` 的 `input.value` 数组（已在真实 DOM 核实 `value="INCOMPLETE"` 等精确值）。
  4. **2 秒防抖与单次请求**：维护组件内 `autoApplyTimer` 与 `pendingAutoFilters` 映射；每次勾选变更清空并重启 2000ms 定时器、更新该列 `values` 快照。满 2000ms 无新变更时执行一次合并应用（复用内部 `applyFilterMap`，逻辑与 `handleFilterChange` 完全一致：合并入 `columnFilters`、`query.page = 1`、单次 `fetchData()`、emit `'filter-change'`）。浮层保持打开或已关闭都能正确应用（用户勾完直接点别处关闭浮层也照常应用）。
  5. **手动按钮优先且不重复请求**：内部抽 `applyFilterMap(filterMap)` 供定时器与 `handleFilterChange` 共用。原生 `filter-change`（手动点「筛选」或浮层「重置」触发）到来时，先取消定时器、合并未决 `pendingAutoFilters` 与事件载荷（事件值优先，含空数组 `[]` 覆盖未决值）一次性应用并清空未决状态——保证 2 秒内手动点「筛选」立即生效且后续不再二次请求；浮层「重置」同理立即清空该列。顶部 `handleReset` 也先取消定时器与未决状态，再执行原有重置单次查询——保证 2 秒内点顶部「重置」后不会把旧勾选条件又自动套回来。
  6. **既有 `fetchSeq` 保护**：`applyFilterMap` 与防抖取数继续走带 `fetchSeq` 的 `fetchData`，避免慢响应覆盖新结果。

---

## 9. 防抖等待期加载动画反馈（2026-12-29 用户指令）

- 用户反馈：勾选变更后 2 秒内无视觉反馈、到点数据突然变化；要求「进行筛选变更操作后，2 秒内有一个加载动画，而不是一下子就产生数据的变化」。
- 交互设计：
  1. 勾选/取消发生的**瞬间**（t=0）即置 `loading = true` 并显示自定义加载提示文案 `筛选条件已变更，2 秒无新变更后自动筛选…`（`el-table` 的 `element-loading-text` 绑定响应式 `loadingText` ref，默认淡色遮罩 + Element Plus 旋转加载图标，旧数据在遮罩下保持静态不跳变）。
  2. 整个 2 秒倒计时与随后的接口请求期间加载动画**连续保持不中断**（`loading` 不在计时结束与请求开始之间闪断）；2 秒内再次修改勾选仅重置倒计时与文案，加载遮罩保持显示。
  3. 计时满 2 秒进入 `fetchData` 后文案切回默认加载（`loadingText = undefined`）直至最新响应返回并写入 `rows`/`total`，随后 `loading` 置 `false` 遮罩按 Element Plus 内置过渡淡出，露出新筛选数据。通过 `finally` 条件 `seq === fetchSeq && autoApplyTimer === null` 保证：若请求在途期间用户又触发了新的防抖计时，旧请求完成不会提前撤下新等待期的加载遮罩。
  4. 边界防卡死：浮层为空快照等不发起请求的极端分支显式 `loading = false`；手动点「筛选」、浮层「重置」、顶部「重置」先取消计时与提示文案后由 `fetchData` 延续 `loading=true` 至响应完成；卸载组件由 Vue 销毁遮罩并清理计时。
- 纯前端 `DataTablePage.vue` 单点实现，全部表头筛选列统一生效；后端 Java 与数据库零改动（随静态产物同步 jar 后一次受控重启使 `18001`/`18101` 一致）。
