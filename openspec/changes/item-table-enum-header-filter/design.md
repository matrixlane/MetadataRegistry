## Context

共享列表组件 `metadata-registry-ui/src/components/DataTablePage.vue`（基于 Element Plus 2.8.5 `el-table`）承载大部分 Item 实体列表，当前仅将 `page`/`size`/`q`/`sort` 传给各页 `fetchFn`。11 个目标列表后端均为 `Specification` + `ItemListSorts.findAll(repository, spec, pageable)` 模式，尚无 `status` 过滤参数；概念域/值域已有 `byType(String)`。`Item` 是 30+ 子类的 `JOINED` 继承根，受管链 `IdentifiedItem` 与 `AdministeredItem` 通过 `item_id` 关联到 `Item`，`RegistrationState.registrationStatus` 为 `EnumType.STRING`。

已确认 Superpowers 设计稿：`docs/superpowers/specs/2026-12-29-item-table-enum-header-filter-design.md`（2026-12-29 用户确认方案 A）。行为契约见 `specs/item-table-enum-header-filter/spec.md`。

环境约束：
- 工作区存在大量并行未提交改动（含多个目标 `*List.vue` 尾部的 `useAutoOpenEdit`、`zh-CN.json`、`README.md` 等），实现必须增量 Edit、不覆盖整文件、不执行 `git checkout`/`reset`，且未经用户要求不执行 `git commit`。
- 本机 `18001` 正在运行用户个人版实例，验证期间不得中断或污染其数据库；使用 `scratch/` 下独立 SQLite 副本库与独立端口实例做验证。

## Goals / Non-Goals

**Goals:**
- 在 `DataTablePage` 提供一次实现、各列表页仅需声明列 `filters` 与 `column-key` 即可接入的服务端表头多选筛选机制。
- 用统一、可单测的 `ItemListFilters` 子查询 `Specification` 为 11 个列表接口增加 `status` 过滤，规避 SQLite 64 表连接限制并保证 `totalElements` 精确。
- 保留既有 Java 调用签名与 API 兼容行为；改动位置与并行未提交改动隔离。

**Non-Goals:**
- 不修改 `AdministeredItemList`（注册项页已有 `status-filter`）或 `WorkspaceView` 的过滤功能。
- 不修改 `registrationStatus.INCOMPLETE` 的中文文案「不完整」，不新增标准条款解释性 tooltip。
- 不新增数据库列/表/迁移脚本，不改实体继承与 JPA 映射，不引入新第三方依赖。

## Decisions

### D1：采用服务端远程筛选，不设 `filter-method`
- 选择在 `DataTablePage` 的 `el-table` 上监听 `@filter-change`，列上仅配置 `column-key` 与 `:filters`（`filter-multiple` 默认 `true`）。
- 源码依据：Element Plus `execFilter` 只在 `column.filterMethod` 存在时对当前页 `_data` 做本地过滤；不设 `filter-method` 时只触发事件、不裁剪本地行，因此表格展示完全由后端分页结果驱动，`totalElements` 与页码准确。
- 备选方案：Element Plus 本地 `filter-method` —— 只能过滤当前页 10/20/50 条，跨页漏数据且分页总数不变，否决。

### D2：`column-key` 即后端查询参数名，多值逗号拼接为单个字符串参数
- Element Plus `updateFilters` 返回的 `filter-change` 负载键为 `col.columnKey || col.id`。统一约定筛选列写 `column-key="status"` 或 `column-key="type"`，`DataTablePage` 将非空数组拼为 `values.join(',')` 存入内部 `columnFilters: Record<string, string>`，空数组删除该键。
- `fetchData()` 传参为 `{ ...query, ...columnFilters, page: query.page - 1 }`，得到标准 `status=INCOMPLETE%2CRECORDED` 字符串参数，避免 axios 默认把数组序列化为 `status[]=...` 导致 Spring 无法按预期绑定的问题。
- 变更筛选时 `query.page = 1` 后直接调用一次 `fetchData()`，并向父组件透传 `emit('filter-change', { ...columnFilters })`（本期 11 个页面无需写 `fetchFn` 包装）。
- 顶部 `handleReset()`：先删除 `columnFilters` 全部键，再调用 `tableRef.value?.clearFilter()` 与 `clearSort()`（已核实 Element Plus 内部以 `silent: true` 提交，不会回抛 `filter-change`/`sort-change` 造成二次请求），随后清空 `q`/`sort`、设 `page = 1` 并单次 `fetchData()`。
- 备选方案：每列定义 `filter-method` 在页面层拼查询 —— 11 页重复 11 份包装代码且容易误触发本地过滤，否决。

### D3：共享筛选选项常量模块，文案与单元格一致
- 新增 `metadata-registry-ui/src/constants/registrationStatus.ts`：导出 `REGISTRATION_STATUS_VALUES`（10 个标准注册状态码常量数组）与基于 `t` 的选项构造函数，输出 `{ text: t('registrationStatus.' + code), value: code }`。
- 概念域/值域类型选项复用页面现有 `typeLabel` 映射的三个叶子类型（`DESCRIBED` / `LOCAL_ENUMERATED` / `REFERENCE_ENUMERATED`），不单独在表头放 `ENUMERATED` 聚合伪类型（避免选项文字与单元格标签不一致）；后端仍兼容外部传 `ENUMERATED`。
- 使用 `computed` 包装选项数组以响应语言切换。

### D4：状态过滤用 `EXISTS` 相关子查询而非主查询 JOIN
- 新增 `metadata-registry-web/.../service/ItemListFilters.java`：
  - `parseRegistrationStatuses(String raw)`：逗号切分 → `trim` → `toUpperCase(Locale.ROOT)` → 去空 → 去重（保持顺序）→ `RegistrationStatus.valueOf`；空输入返回 `List.of()`；非法值抛 `IllegalArgumentException`，由既有 `GlobalExceptionHandler` 映射为 HTTP 400 + `ApiCodes.BAD_REQUEST`。
  - `byRegistrationStatuses(Collection<RegistrationStatus> statuses)`：`statuses` 为空返回 `null`；非空时构造 `Subquery<UUID>`，`sq.from(AdministeredItem.class)`，`sq.select(ai.get("item").get("id"))`，条件 `ai.get("item").get("id") = root.get("id") AND ai.get("registrationState").get("registrationStatus") IN (:statuses)`，外层 `cb.exists(sq)`。
- 理由：`ai.item.id` 走外键列比较不初始化 `Item` 继承实体；`IdentifiedItem` 自 2026-10-09 起已降为 `@MappedSuperclass`（`identified_item` 表取消），子查询只涉及 `administered_item` / `registered_item` / `registration_state` 三张表，主查询 FROM/JOIN 表数零增加，不放大行基数、无需 `distinct`，SQL Server / SQLite / 达梦均支持标准 JPQL `EXISTS`。
- 语义：无受管链或无 `registration_state` 的条目在 `status` 为空时正常返回，指定状态时自然不被 `EXISTS` 命中。

### D5：`type` 多值在 `byType(String)` 内解析逗号，Service 用重载保持兼容
- `ConceptualDomainService.byType(String)` 与 `ValueDomainService.byType(String)` Java 签名不变：若不含逗号，完全走原 switch 分支（含 `ENUMERATED` 与未知值返回 `null` 行为）；若含逗号，拆分各 token 复用单值分支逻辑并用 `cb.or` 合并非空谓词（全空则返回 `null`）。
- Service 层保留旧 `list(...)` 方法并委托新重载：
  - 9 个普通服务保留 `list(String keyword, Pageable pageable)` → 委托 `list(String keyword, List<RegistrationStatus> statuses, Pageable pageable)`（传 `List.of()`）；
  - 概念域/值域保留 `list(String keyword, String type, Pageable pageable)` → 委托 `list(String keyword, String type, List<RegistrationStatus> statuses, Pageable pageable)`（传 `List.of()`）。
- Controller `list` 新增 `@RequestParam(required = false) String status`，先调用 `ItemListFilters.parseRegistrationStatuses(status)`；若返回列表为空（参数未传或空白），**调用既有旧重载**（`service.list(q, pageable)` 或 CD/VD 的 `service.list(q, type, pageable)`），非空时才调用新重载。这样既能保证 HTTP 不传 `status` 时走原有执行路径，又能继续命中既有测试如 `NamingConventionControllerTest` 中的 `when(service.list(any(), any()))` 二参 Mockito stub。`status` 以 `String` 接收可避免 Spring 对 `@RequestParam List<RegistrationStatus>` 的转换器差异，并统一由我们的解析器产出中文明确错误信息的 400。
- 理由：`ItemKeywordIdentifierSearchIntegrationTest` 直接调用旧 `list` 签名；Controller 在 MockMvc 测试中走 HTTP 参数，旧签名保留同时满足源码与二进制调用兼容。

### D6：11 个目标 Controller 与 Service 清单及列配置映射

| 序号 | 页面路由 | Controller 基路径 | 新列 `column-key`（参数名） | 列 `prop` | 类型筛选 |
|---|---|---|---|---|---|
| 1 | `/conceptual-domains` | `/api/v1/conceptual-domains` | `type`、`status` | `type`、`meta.registrationStatus` | 3 叶子类型 + 10 状态 |
| 2 | `/value-domains` | `/api/v1/value-domains` | `type`、`status` | `type`、`meta.registrationStatus` | 3 叶子类型 + 10 状态 |
| 3 | `/data-elements` | `/api/v1/data-elements` | `status` | `meta.registrationStatus` | 10 状态 |
| 4 | `/data-element-concepts` | `/api/v1/data-element-concepts` | `status` | `meta.registrationStatus` | 10 状态 |
| 5 | `/object-classes` | `/api/v1/object-classes` | `status` | `meta.registrationStatus` | 10 状态 |
| 6 | `/properties` | `/api/v1/properties` | `status` | `meta.registrationStatus` | 10 状态 |
| 7 | `/data-types` | `/api/v1/data-types` | `status` | `meta.registrationStatus` | 10 状态 |
| 8 | `/data-type-schemes` | `/api/v1/data-type-schemes` | `status` | `meta.registrationStatus` | 10 状态 |
| 9 | `/value-meanings` | `/api/v1/value-meanings` | `status` | `meta.registrationStatus` | 10 状态 |
| 10 | `/contexts` | `/api/v1/contexts` | `status` | 补 `meta.registrationStatus` | 10 状态 |
| 11 | `/naming-conventions` | `/api/v1/naming-conventions` | `status` | 补 `meta.registrationStatus` | 10 状态 |

### D7：主工作区增量修改 + 隔离运行实例验证，不提交 git
- 因并行 `useAutoOpenEdit` 改动已在工作区且位于各列表页文件尾部，直接在主工作区用精确上下文 Edit 修改顶部模板列与 import 区最稳妥（优于从 HEAD 建 worktree 后回搬差异）。
- 后端测试用 Maven `mvn test` 生命周期（不用 `-Dtest` 多类在 Git Bash→cmd 管道易静默跳过的写法，单类或包路径稳妥执行）；前端用 Vitest 与 `vue-tsc`。
- 运行态验证在 `scratch/item-table-enum-header-filter/` 下准备 SQLite 副本库（或直接由基线脚本/预置库拷贝）与独立端口（如 `18086`）后端、独立 Vite dev server（代理到该后端端口），前端构建产物输出隔离目录；不在未确认前覆盖 `18001` 正在运行的 jar/static。

### D8：追加值域「数据类型」关联列筛选（`dataTypeId` 外键过滤 + 动态候选选项）
- 背景：用户追问值域「数据类型」为何未作筛选条件。核对确认值域「值域类型」（`type` 枚举）与「数据类型」（`dataTypeLabel` 关联标签）是两列；原方案把「类型」落在枚举列，未覆盖关联列。用户明确指令「补上」，并入本变更归档前范围。
- 后端：
  - `ItemListFilters.parseDataTypeIds(String raw)`：逗号分隔 → trim → 去空段 → 去重（保序），空输入返回 `List.of()`；任一段非法 UUID 抛 `IllegalArgumentException("无效的数据类型 ID: " + token)`，由 `GlobalExceptionHandler` 统一映射 HTTP 400 + `code=400`。
  - `ValueDomainService` 新增 `list(String keyword, String type, List<RegistrationStatus> statuses, List<UUID> dataTypeIds, Pageable pageable)` 5 参重载；既有 3 参和 2 参 `list` 重载全部保留并委托给 5 参重载（空列表参数）。`byDataTypeIds(List<UUID>)` 使用 `root.get("dataType").get("id").in(ids)` 直接作用于 `value_domain.data_type_id` 外键列，不 join `data_type` 表、不放大行数。
  - `ValueDomainController.list` 追加 `@RequestParam(required = false) String dataTypeId`（位于 `pageable` 前）：先解析 `statuses` 与 `dataTypeIds`，二者均空时调原 `service.list(q, type, pageable)`，否则调 5 参重载；`@Operation` 描述补 `dataTypeId`。
- 前端（仅改 `ValueDomainList.vue`，通用 `DataTablePage` 零改动）：
  - 「数据类型」列改为 `prop="dataTypeLabel" column-key="dataTypeId" label="数据类型" width="140" :filters="dataTypeFilters"`，不设 `filter-method`。
  - `onMounted` 从 `dataTypeApi.list` 分页拉取全部数据类型（每页 200，按 `totalElements` 翻页上限保护循环，失败由全局拦截器提示且不阻塞列表初始加载），保存 `id` 与 `label`；`dataTypeFilters = computed(() => dataTypeItems.value.map(dt => ({ text: dt.label || dt.id, value: dt.id })))`。
  - 已实测本机 `dataTypeApi.list` 的 `label` 与值域 `dataTypeLabel` 在抽查 50 行上 **0 不一致**，选项文字与单元格一致；全库数据类型仅 8 个，复选列表直接可读。
  - 选中的 `dataTypeId` 值（UUID 字符串，无逗号）由 `DataTablePage` 自动逗号拼接为 `dataTypeId` 请求参数，变更回第 1 页、顶部 `clearFilter()`/「重置」均无需额外处理。

### D9：表头筛选勾选 2 秒防抖自动应用（纯前端 `DataTablePage` 统一实现）
- 用户明确交互要求：取消强制点「筛选」按钮的心智负担，勾选变更后 2 秒内无新变更即自动应用当前筛选。
- 实现位置与范围：全部在共享 `metadata-registry-ui/src/components/DataTablePage.vue` 完成（后端 Java 逻辑零改动、12 处筛选列自动共享；部署态随前端静态产物更新（已用 `package -DskipTests` 重打 fat jar 并经受控重启使 `18001` 直连页与 `18101` 同步生效））。
- 关键机制（经 Element Plus 2.8.5 源码与真实 Chrome DOM 核实）：
  - EP 多选浮层勾选时仅写 `column.filteredValue`（`upDataColumn`），不发 `filter-change`；原生 `<input type="checkbox">` 的 `change` 事件冒泡到 `document` 时浏览器已完成 `checked` 状态切换。故在 `onMounted` 注册 `document` 冒泡 `change` 监听，`onBeforeUnmount` 移除并清理计时器。
  - 过滤目标事件：`target` 为 `HTMLInputElement` 且 `type === 'checkbox'`，且 `target.closest('.el-table-filter')` 存在（区分非筛选浮层 checkbox）。用触发按钮 `aria-controls` 等于弹层 `id` 在本组件 `tableRef` 根 DOM 中定位触发按钮以确认弹层属于本表格实例（多 `DataTablePage` 实例隔离）。
  - 参数名与取值：由触发按钮所在 `th` 与本组件列上下文（`th.classList.contains(col.id)`，回退列索引）匹配得到 `col.columnKey || col.id`；选中值取该弹层内 `input.checked` 为 `true` 的 `input.value` 字符串数组（与手动 `filter-change` 值完全一致，空选择为 `[]` 表示清除该列筛选）。
- 计时与合并规则：组件内 `autoApplyTimer` + `pendingAutoFilters: Record<string, unknown[]>`。每次勾选事件先 `clearTimeout` 再重设 2000ms 定时器并更新 `pendingAutoFilters[key] = values`。抽出内部纯应用函数 `applyFilterMap(filterMap)`（做现有 `handleFilterChange` 的更新 `columnFilters`、回 `page=1`、`fetchData()`、emit `'filter-change'` 逻辑）；`handleFilterChange` 保留给 `<el-table @filter-change>` 绑定，行为改为：先 `clearAutoApplyState()`（清 timer + 清空 `pendingAutoFilters`）得到未决快照，再 `applyFilterMap({ ...pendingSnapshot, ...eventFilters })`（事件中的空数组 `[]` 自然覆盖同列未决非空值，保证手动「筛选」或浮层「重置」不被旧未决覆盖）。
- 定时器回调：先把 `autoApplyTimer` 置 null 并取出快照清空 `pendingAutoFilters`，再调 `applyFilterMap(snapshot)`（不再经 `handleFilterChange` 以免清状态逻辑混淆；合并语义一致）。浮层是否打开均通过 `handleFilterChange` 共享路径直接应用，不依赖浮层按钮（避免勾选清空后 EP 原生「筛选」按钮 `disabled` 导致无法提交的空选择漏洞）。
- `handleReset`（页面顶部重置）开头调用 `clearAutoApplyState()` 清空 timer 与未决快照，保证顶部重置后旧勾选不会延迟复活；`onBeforeUnmount` 同样清理 timer、未决快照并移除 `document` 监听。

### D10：2 秒防抖等待期加载动画状态机（`loading` 覆盖倒计时 + 请求全程）
- 用户要求勾选变更后有加载动画过渡，而不是表格静止 2 秒后数据突变。
- 模板 `<el-table>` 增加 `:element-loading-text="loadingText"`（`loadingText = ref<string | undefined>(undefined)`）；`v-loading="loading"` 沿用既有绑定（EP 遮罩内置淡入淡出过渡）。提示文案定为「筛选条件已变更，2 秒无新变更后自动筛选…」。
- 状态衔接（不闪断、不提前关、不卡死）：
  - `handleDocumentCheckboxChange` 设置计时器同时立即 `loading.value = true`、`loadingText.value = '筛选条件已变更，2 秒无新变更后自动筛选…'`；连续变更重复此赋值（`loading` 已为 true 无变化，不闪断）。
  - `clearAutoApplyState()` 清理 timer 和未决键并把 `loadingText.value = undefined`，**不**把 `loading` 置 false（因为它随后总会被立即请求接续，或位于卸载流程）。
  - `flushAutoApply()` 快照未决项后调用 `clearAutoApplyState()`，若快照为空防御性置 `loading.value = false` 后返回；否则调 `applyFilterMap(snapshot)` → `fetchData()` 保持 `loading=true` 直至响应写回。
  - `fetchData` 的 `finally` 改为 `if (seq === fetchSeq && autoApplyTimer === null) loading.value = false;`：当在途请求返回时若用户又触发了新的防抖计时（`autoApplyTimer !== null`），不提前撤下遮罩，等新计时与最新请求完成后统一关闭。`loadingText` 在 `clearAutoApplyState()` 已置空，因此网络请求阶段显示默认加载动画（或沿用纯图标加载样式），直至结果渲染完成淡出。
- 测试策略：fake timers + 可控 deferred Promise 验证从勾选瞬间 → 倒计时 1999ms → 请求未返回 → 响应写入之间 `loading` 与 DOM `.el-loading-mask` 连续可见、期间 `rows` 不变，最后响应后才隐藏；并覆盖连续变更不闪断、手动筛选/顶部重置平滑衔接与取消全选后正常撤下。

## Risks / Trade-offs

- [Risk] `status` 参数值解析或子查询 JPQL 属性路径与实体字段名不一致导致启动或查询报错 → Mitigation：已核实 `AdministeredItem` 继承自 `IdentifiedItem`（含 `item` 字段、`id` 继承自 `Entity`）且含 `registrationState.registrationStatus`；先写 SQLite 集成测试观察失败再实现，并在集成测试中断言 SQL 正常执行与结果精确。
- [Risk] 顶部「重置」触发 `clearFilter` 与手动请求重复并发 → Mitigation：依赖 Element Plus 源码已确认的 `silent: true` 行为，并在 Vitest 中显式断言重置后 `fetchFn` 调用次数恰好 +1。
- [Risk] 改动触碰带并行未提交修改的文件被误覆盖 → Mitigation：所有 Edit 使用最小唯一锚点替换；实施前后用 `git diff` 核对每个文件仅新增本变更片段，保留原有未提交差异。
- [Risk] 11 页模板批量改动漏配某列 `column-key` 或误加 `filter-method` → Mitigation：为列表页编写参数化/组件级 Vitest 断言列定义（`columnKey`、`filters` 值集合、无 `filterMethod`），并在隔离环境用 Playwright UI + 内置浏览器实测概念域与抽查另一页面。
- [Trade-off] `status` 采用逗号分隔单参数而非 REST 数组重复参数 → 换取 `String` 解析完全可控、URL 简短、axios 无 `paramsSerializer` 全局副作用；逗号在状态枚举码中不出现，无转义歧义。

## Migration Plan

- 无数据库迁移、无配置项变更，后端重启即生效。
- 交付物打包顺序（待验证通过后，且不在用户未确认时中断 `18001`）：先构建后端新 jar 与前端 `dist`（`vite build`），在隔离端口用副本库完成端到端验收；是否部署替换本机 `18001` 运行实例由用户在评审汇报后决定。
- 回滚：代码层面本次均为增量新增（新文件 + 增量方法/参数），回退本变更补丁即可恢复原状；数据库无任何结构或数据写入变更，无需数据回滚。
