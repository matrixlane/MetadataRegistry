# 会话记录：item-table-enum-header-filter（2026-12-29）

## 1. 需求与确认

- 用户诉求：元数据项目（Item）实体表格中有枚举值的关键属性列（例如「类型」「状态」）支持点击表头选择筛选值筛选数据，例如筛出状态为「未完成」的数据行。
- 走项目强制 `superpowers-openspec-superpowers-workflow`：
  - Superpowers 设计稿 `docs/superpowers/specs/2026-12-29-item-table-enum-header-filter-design.md`（初版列 2 方案对比，推荐方案 A）；经 AskUserQuestion 禁用约束以文本请用户确认，用户回复「方案 A」确认：
    - 范围 11 个同构 Item 实体列表：概念域（类型+状态）、值域（值域类型+状态）、数据元、数据元概念、对象类、特性、数据类型、数据类型方案、值含义、上下文、命名规范（后 9 个为状态）。不追加注册项页 `AdministeredItemList` 与工作空间 `WorkspaceView`。
    - 状态口径：「未完成」指 `INCOMPLETE`，筛选项文案与表内单元格一致（当前中文为「不完整」），不全局改名。
- OpenSpec 变更：`openspec/changes/item-table-enum-header-filter/`（`proposal.md`、`design.md`、`specs/item-table-enum-header-filter/spec.md`、`tasks.md`），`openspec validate item-table-enum-header-filter --strict` 通过，`openspec status` 显示 `isPlanningComplete: true`。全程未使用 OpenSpec apply。
- 实施计划：`docs/superpowers/plans/2026-12-29-item-table-enum-header-filter.md`。
- 按项目规则与用户未要求提交约束：**未执行任何 git commit / git add，未执行 `openspec archive`**；停在代码审查通过后等待用户回复 `continue-archive`。

## 2. 实现要点

### 前端
- `DataTablePage.vue`：`el-table` 监听 `@filter-change`；筛选列约定 `column-key` 即后端查询参数名；`columnFilters` 存非空多值的逗号拼接串（空数组删 key）；`fetchData` 传 `{ ...query, ...columnFilters, page: query.page - 1 }` 且增加单调递增 `fetchSeq` 防旧响应覆盖新结果（评审 Minor 1 经 TDD 修复）。`handleFilterChange` 重置 `query.page = 1`、单次取数并 `emit('filter-change', ...)`；`handleReset` 清空 `columnFilters` + `clearFilter()` + `clearSort()`（已核实 EP 源码两者均 `silent: true` 不回抛事件）+ 清 `q`/`sort`/`page=1` 单次取数。`defineExpose({ fetchData })` 签名不变。
- 新增 `src/constants/registrationStatus.ts`：`REGISTRATION_STATUS_VALUES`（10 个标准注册状态）与 `buildRegistrationStatusFilters(t)`。
- 11 个列表页：`column-key`（`type` / `status`）+ `:filters` + 不设 `filter-method`；`ContextList` 与 `NamingConventionList` 补 `prop="meta.registrationStatus"`（不加 `sortable`）；`typeFilters` 取 3 叶子类型复用页面 `typeLabel`；`statusFilters` 由 `computed` 包 `t` 保证语言切换响应。
- `types/common.ts` `PageQuery`：仅 `PageQuery` hunk 增 `type?: string` 并更新 `status` 注释（其余并行 hunk 原样保留）。

### 后端（`metadata-registry-web`）
- 新增 `service/ItemListFilters.java`：`parseRegistrationStatuses(String)`（逗号分隔、trim、转大写、去空白、有序去重，非法值抛 `IllegalArgumentException` → `GlobalExceptionHandler` 返回 HTTP 400 + `code=400`）；`byRegistrationStatuses` 用 `AdministeredItem` 子查询 `EXISTS`（`ai.item.id = root.id` 且 `registrationState.registrationStatus IN`）。
  - 关键表事实：`IdentifiedItem` 已是 `@MappedSuperclass`（`identified_item` 表已取消），子查询只涉及 `registered_item` / `administered_item` / `registration_state` 三张表，主查询零新增 join，远离 SQLite 64 表上限。
- 11 个 Service：旧 `list(...)` 签名全部保留并委托新重载（`statuses = List.of()`）；新重载以 `statusSpec` 与 `byKeyword`/`byType` 做 `Specification.and`。CD/VD `byType(String)` 支持逗号多值 OR（拆 token 复用 `bySingleType` 后用 `Specification.or` 合并，单 token 不调用 `.or` 行为与原先 100% 一致），Javadoc 已同步多值说明。
- 11 个 Controller：新增 `@RequestParam(required=false) String status`；先 `parseRegistrationStatuses`，**为空时调旧重载**（保护 `NamingConventionControllerTest` 的 `when(service.list(any(), any()))` 二参 Mockito stub），非空调新重载。CD/VD `@Operation` 描述同步 `status` 与多值说明。

## 3. TDD 红绿与回归证据

### 后端（命令均走 `./mvnw.cmd test` 生命周期，`-pl metadata-registry-web -am -Dsurefire.failIfNoSpecifiedTests=false`，`MAVEN_OPTS="-Duser.language=en -Duser.country=US"`）
- `ItemListFiltersTest`：RED = 编译失败 10 处 `cannot find symbol: ItemListFilters` → GREEN 5/5（`mvn-unit.log`）。
- `ItemListStatusFilterIntegrationTest`：RED = 编译失败 7 处 `list` 重载不存在 → 初版 GREEN 6/6（`mvn-it.log`）；评审补强后 7/7，连同 `ItemListFiltersTest` 共 **12/12 BUILD SUCCESS**（`mvn-review-it.log`）。补强内容：为 11 类实体在测试方法事务内补齐 `INCOMPLETE`+`RECORDED` 完整闭环夹具，全部 11 端点断言 `0 < expectedInc < totalAll` 且 `totalElements == content.size() == expectedInc`、每行 `INCOMPLETE`，全部 11 端点逐一断言 `status=INCOMPLETE,BOGUS` 返回 400 `code=400`；新增 `type` 多值+`status`+`q` 三方交集测试（4 条含 2 条各差一维度的干扰行，Service 与 MockMvc 均精确断言只命中预期 2 个 ID）。
- 既有相关回归：`ItemKeywordIdentifierSearchIntegrationTest` / `NamingConventionControllerTest` / `NamingConventionServiceTest` / `ContextControllerTest` / `AdministeredItemControllerTest` 共 **35/35 通过**（`mvn-backend-regression.log`）；`DataTypeSchemeServiceTest` 2/2 通过。
- 全量后端 1779 例三次对照：
  1. 默认跑（`mvn-full-backend.log`）：10F+10E——除既有失败外多出 `VersionHistoryIntegrationTest` 6 个上下文加载错误，根因经 surefire 堆栈定位为 **MCP 固定端口 18201 被本机其他进程占用**（`Connector configured to listen on port 18201 failed to start`），单独加 `-Dmdr.mcp.enabled=false` 跑 `VersionHistoryIntegrationTest` **6/6 通过**（`mvn-vh-mcp-off.log`）。
  2. 全局 `-Dmdr.mcp.enabled=false`（`mvn-full-backend-mcpoff.log`）：虽消掉 VersionHistory 错误，但全局关 MCP 导致 6 项 MCP 自身测试失败——该跑法有自伤性，不作为基线判据。
  3. 最终判据（仅 `-Dmdr.mcp.port=18386` 挪端口、MCP 正常开启，`mvn-full-backend-portshift.log`）：1779 例，**10F + 4E = 14 失败，集中在 6 个类**：`WorkspaceServiceIntegrationTest`（6F+3E=9，项目记录既有 `Workspace×9`）、`ScopedIdentifierConcurrencyIntegrationTest`（1F）与 `SegmentTemplateStrategyIntegrationTest`（1E，既有 `并发锁×2`）、`RegistrySpecificationServiceTest`（1F，`cb.like` 2 参 vs 3 参 Mockito stub 不匹配，既有 `mock×1`）、以及 `CommonBaselineGuardTest`（1F）与 `FreshDatabaseInitializerTest`（1F，工作区并行未提交 `data/scripts` 迁移版本改动导致的守卫不匹配，本变更未触碰脚本或迁移类）。`VersionHistory`、全部 MCP 测试、本变更新增与目标接口测试在三次全量中均全过 → **零新增回归**。

### 前端（`metadata-registry-ui`）
- `DataTablePage.spec.ts`：初版 4 个新用例 RED → GREEN 12/12。评审补强新增「慢返回旧响应不得覆盖最新筛选」用例先观 RED（`expected 'inc-stale' to be 'rec-latest'`，复现真实覆盖），加 `fetchSeq` 后转 GREEN；顶部重置用例强化为预置非空 `q`/`sort`/`status` 和 `page=2` 后断言单次请求清空；新增排序+关键词+多列筛选参数保留用例。
- `enumHeaderFilters.spec.ts`（新建，避免触碰并行脏文件 `ValueDomainList.spec.ts`）：11 页列配置真实挂载断言 `columnKey`/`prop`/`filters` 值与文案且 `filterMethod` 为 `undefined`，RED 11/11 失败 → GREEN 11/11。
- 评审后全量 Vitest：46 文件 **451/451 通过**（`vitest-full-after-review.log`）。
- 评审后 `npm run build`（`vue-tsc --noEmit && vite build`）：**通过**（`frontend-build-after-review.log`）。

## 4. 隔离运行冒烟与实际浏览器验证（全部完成并通过）

- 隔离环境：`scratch/item-table-enum-header-filter/`（根 `scratch/` 被 `.gitignore` 忽略）。用 Python `sqlite3` 在线备份 API 从 `C:\Users\matri\.metadata-registry\data\metadata-registry.db` 只读备份到 `config/data/metadata-registry.db`；在副本库上对已有完整受管链记录的 `registration_state.registration_status` 改值造种子（保持闭环，不裸建半截链），种子分布写入 `seed-info.json`（CD 511 条：INCOMPLETE 12 / RECORDED 5 / STANDARD 494；其中 DESCRIBED INCOMPLETE=7、LOCAL_ENUMERATED INCOMPLETE=5；DE INCOMPLETE=3 / RECORDED=3）。`config/application-local.yml` + 按 `DatasourceFingerprint` SHA-256 算法计算的 `initialization-state.yml` 放同一 `config/` 目录并通过 `-Dmetadata.registry.config.file` 指定，使初始化状态与本地配置完全落在 scratch，不进向导也不读写真实 `~/.metadata-registry`。
- 隔离后端：`18086` 端口（用编译后各模块 `target/classes` 复制到 scratch 的类目录 + 实时生成的 `web-cp.txt` 依赖类路径启动；`-Duser.home`、`-DLOG_PATH` 指向 scratch，`--mdr.mcp.enabled=false`、`--spring.flyway.enabled=false`、`ddl-auto=none`）。用户 `18001`（PID 104276）直接运行 `target/metadata-registry-web-0.1.0-SNAPSHOT.jar`，为避开 Windows 文件锁从未执行 `mvn package` 覆盖该 jar，也从未重启或写入其活库。
- 隔离前端：Vite dev server `15186`（`MDR_BACKEND_PORT=18086 npx vite --port 15186 --strictPort`，走既有 `/api` 代理）。
- **Playwright API 冒烟**（`scratch/item-table-enum-header-filter/api-smoke.spec.ts`，配置 `playwright.config.ts` 用 `createRequire` 引用 UI 包 `@playwright/test`）：
  - 初跑 3 项中第 3 项曾失败（测试脚本自身在 `size=1000` 而 DE 全量 2212 的首页样本中计数，只数到 3 条 INCOMPLETE 中的 2 条，而后端返回 `totalElements=3` 本是对的）；改为翻页拉全量后重跑 **3/3 PASS**。
  - 评审后复跑：`pw-api-after-review.log` **3/3 PASS（8.6s）**。覆盖概念域单/多状态、类型+状态组合、`type` 多值、`ENUMERATED` 兼容、非法状态 400 `code=400`、DE 跨页分页总数精确、全部 11 端点翻页比对全量中 `INCOMPLETE` 精确计数。
- **Playwright UI 冒烟**（`ui-smoke.spec.ts`，真实 Chrome `channel: 'chrome'`）：
  - 初跑曾因测试连续点击下一列快于浮层关闭过渡（两浮层短暂重叠、`.el-popper` 匹配到 2 个「筛选」按钮 strict violation）失败；修正测试在每次确认/重置后断言 `panel` `toBeHidden()` 再开下一列后通过。实测浮层在确认/重置后均能正常关闭（证明产品行为正常）。
  - 评审后加关键词保留多状态交集断言时曾因测试谓词误写 `status === 'INCOMPLETE'`（实际前步活动筛选为 `INCOMPLETE,RECORDED`）等响应超时 90s；改为验证保留多状态集合并比对 API 交集后重跑 `pw-ui-after-review.log` **2/2 PASS（9.9s）**。
  - 覆盖：非枚举列（标识符）无漏斗、状态/类型有漏斗；状态 10 选项；单选「不完整」12 行全「不完整」且分页总数一致、URL `status=INCOMPLETE&page=0`；叠加「类型=描述型」得交集；浮层内单列「重置」只清该列保留状态列；同列多选「不完整+已记录」17 行；关键词 `CD` 叠加保留多状态交集；顶部「重置」恰好 1 次列表请求恢复全量 511 且清空关键词；数据元页筛「不完整」3 行。截图 `ui-cd-status-filtered.png`、`ui-cd-type-status-filtered.png`、`ui-cd-after-reset.png`、`ui-de-status-filtered.png`（均已目视检查）。
- **内置浏览器验证**（`mcp__desktop_browser__run`，`tabId` 用后已 `browser.close_tab` 关闭）：
  - `page.elements.snapshot` 确认仅存在按钮「按 类型 过滤」和「按 状态 过滤」（标识符无漏斗）。
  - 打开状态浮层：`page.visual.snapshot` 确认浮层位置/阴影/10 个复选项及底部按钮布局整齐，未勾选时「筛选」按钮为 `disabled`；勾选「不完整」后按钮变为可用；确认后 `page.wait_for` 命中「共 12 条」，所有可见行均为「不完整」（混有描述型与本地枚举型）。
  - 叠加「类型」勾「本地枚举型」确认后命中「共 5 条」，文本快照与视觉截图确认 5 行均为「本地枚举型」+「不完整」，「类型」与「状态」漏斗均呈绿色激活态，分页器完整显示「共 5 条 / 20条/页 / 第 1 页」。
  - 点击顶部「重置」后命中「共 511 条」恢复全量。
  - 内置浏览器截图已复制保存为 `builtin-status-filter-popover.png`、`builtin-status-filtered-12.png`、`builtin-type-status-filtered-5.png`（原文件在 session `media/` 下）。
  - 小经验：`page.visual.snapshot` 偶发首次 `PAGE_NOT_READY` 超时，间隔后单独重发一次即成功；内置浏览器点击动作与依赖结果的快照绝不要并行调用（会读到点击前状态）。
- 清理：测试完成后停止隔离后端与 Vite 任务，并用 `netstat`+PowerShell 命令行核对后 `taskkill` 清理 `npx` 退出后残留的孤儿 Vite node 子进程（PID 88376、68308 等），最终确认 `18086`、`15186` 均无 LISTENING；`18001` `GET /api/v1/startup/status` 实测仍 `ready: true` 未受影响。

## 5. GitNexus、影响分析与代码审查

- GitNexus：会话开始索引 stale，已多次运行 `node .gitnexus/run.cjs analyze --index-only` 刷新（每次均警告 FTS BM25 索引构建失败、BM25 禁用，但图节点与向量边可用）。曾因新增 Markdown 被 status 判 stale 重新 analyze。注意 `impact` 传 `file_path` 会 `not found`；不传 `file_path` 用类名可稳定命中，`impact` 个别节点（如 `DataTablePage`）返回 NUL 字符填充的异常 id 按 `UNKNOWN` 处理并用 Grep 文本搜索兜底（29 处 `<DataTablePage>` 引用，`fetchData` 经 `defineExpose` 签名不变）。
- `byType` 方法级 `impact` 返回 **CRITICAL**（d1=1 直接调用、第 3 层传递闭包 304 节点）：在编辑任何生产代码前已用 `NotifyUser` 明确告警用户，说明不豁免风险，并用 Grep 核实 `byType(` 全仓仅 2 处同文件 `list` 调用；实现保持 Java 签名与单值分支逐字不变。
- 11 Service 类级 impact 为 LOW/MEDIUM/UNKNOWN（4 个 UNKNOWN 已 Grep 核实调用方），11 Controller 类级上游均 UNKNOWN（Spring 注解路由无 Java 静态调用边，Grep 确认无 Java 直接 `controller.list(` 调用）。
- 最终 `detect_changes(scope: "all")`（刷新索引后）：响应顶层仅 `summary` / `changed_symbols` / `affected_processes`，**无任何 `partial` 或 `truncated` 字段**；`summary.changed_files=205`、`risk_level="critical"` 系整个工作区并行未提交改动合计所致，非本变更独立风险；本变更逐文件 diff 由评审代理核对与并行改动无交叉覆盖。
- 独立代码审查（`Agent` `subagent_type: "coder"`，严格只读）：
  - 首轮 `agent-1`：**With fixes**，0 Critical、2 Important（11 端点过滤/400 断言可能空泛；三方交集与排序保留缺直接断言）、5 Minor（旧响应乱序覆盖、改每页条数双请求、`DataTablePage` 顶部重置用例未预置非空 q/sort、`byType` Javadoc 漏多值、`tasks.md` 部分已完成项未勾）。
  - 修复：Important 1、Important 2、Minor 1（`fetchSeq` TDD）、Minor 3、Minor 4、Minor 5 全部修复并重跑全量前端/后端/Playwright 验证通过；Minor 2（既有分页器改每页条数压缩页码连发请求）有意保留不改以免扩大变更面，记录遗留。
  - 复审（`resume: "agent-1"`）：全部修复逐项核实通过，0 Critical / 0 Important 遗留，最终结论 **Ready to merge: Yes**。

## 6. 文档同步、静态产物与交付状态

- `README.md`：仅将第 237 行改为 `` `src/components/DataTablePage.vue` — 通用列表页（分页/搜索/枚举列服务端表头筛选/CRUD） ``（单行增量 Edit，保留并行 README 改动）。
- `docs/architecture/ARCHITECTURE.md`：检查无 `DataTablePage`/列表页筛选段落，本次无模块结构或核心执行流程大改且该文件由 GitNexus 生成，未手工改写。
- 前端 `dist` 已按项目惯例同步到 `metadata-registry-web/src/main/resources/static/`（清旧 `static/assets` 后拷贝 `dist`，哈希文件替换加 `index.html` 修改）。**注意**：`static` 是从当前含并行改动的工作区构建的，内含并行 `useAutoOpenEdit`、个人版账户等变更的打包产物，后续按 OpenSpec 变更分组 `git commit` 时 `static` 无法按 hunk 干净拆分，需与用户确认是一并提交还是分组后在干净分支重打 `static`。
- 本机用户日常使用的 `18001` 仍运行旧 jar（未重启、未 `package` 覆盖锁定的 jar、活库零写入），因此用户在 `18001` 浏览器里要看到新表头筛选，需要后续确认部署新 jar 并重启该实例（届时须先处理 jar 文件锁并按项目 supervisor/启动器规则重启）。
- 未执行 `git commit`，未执行 OpenSpec 归档。按 AGENTS 阶段规则停在评审完成，等待用户回复 `continue-archive` 后再归档。


---

## 7. 追加值域「数据类型」筛选、用户报障排障与 `18001`/`18101` 现场部署（2026-12-29 续）

### 7.1 追加「数据类型」筛选（用户追问后指令「补上」）

- 原因说明：值域「值域类型」（`type` 枚举）与「数据类型」（`dataTypeLabel` 关联 `DataType` 外键标签，`ValueDomainList.vue` `prop="dataTypeLabel"`）是两列；方案 A 只覆盖了固定枚举列。用户回复「补上」确认并入当前变更归档前范围。
- 后端：
  - `ItemListFilters.parseDataTypeIds(String)`：逗号切分、trim、去空段、`LinkedHashSet` 去重保序，36 位长度守卫 + `UUID.fromString`，非法值抛 `IllegalArgumentException("无效的数据类型 ID: ...")` → 全局处理器 HTTP 400 `code=400`。
  - `ValueDomainService`：保留原 3 参 `list(keyword, type, pageable)` 与原 4 参 `(keyword, type, statuses, pageable)` 重载均委托新 5 参 `(keyword, type, statuses, dataTypeIds, pageable)`；新增私有 `byDataTypeIds(List<UUID>)` 用 `root.get("dataType").get("id").in(ids)` 直接走 `value_domain.data_type_id` 外键列比较（不 join `data_type` 表，UUID 对象绑定同实体 JavaType）。
  - `ValueDomainController`：参数顺序 `q, status, type, dataTypeId, pageable`；`statuses` 与 `dataTypeIds` 均空时走原 3 参调用，否则调 5 参重载；`@Operation` 同步。
- 前端（仅 `ValueDomainList.vue`）：
  - `数据类型` 列改为 `prop="dataTypeLabel" column-key="dataTypeId" label="数据类型" width="140" :filters="dataTypeFilters"`（无 `filter-method`）。
  - `onMounted(loadDataTypeOptions)` 经 `dataTypeApi.list({ page, size: 200 })` 分页循环（`seen` 去重、上限 20 页保护、`all.length >= totalElements || content.length === 0` 停止，失败 catch 留空不阻塞首屏）拉取数据类型，`dataTypeFilters` 生成 `{ text: dt.label || dt.id, value: dt.id }`。已实测 `/data-types` `label` 与行内 `dataTypeLabel` 50 行 0 不一致（同源首选指称语言权重）。
- TDD 证据：
  - `parseDataTypeIds` 单测先 RED（编译缺方法 7 处）后实现转绿 8/8。
  - HTTP `dataTypeId` 集成测试在改 Controller/Service 前运行出现**运行时红态 `expected: 4L but was: 6L`**（旧接口忽略 `dataTypeId`），实现后 `mvn-dt-green.log` **25/25 通过**（`ItemListFiltersTest` 8 + `ItemListStatusFilterIntegrationTest` 8 + `ItemKeywordIdentifierSearchIntegrationTest` 9）。
  - 前端 `enumHeaderFilters.spec.ts` 新增 3 用例先 RED（缺 `column-key`/`filters`/漏斗触发器）后实现转绿（定向 28/28）；全量 Vitest `vitest-full-dt.log` **454/454 通过**，`npm run build` `frontend-build-dt.log` **通过**。
- 全量后端（`-Dmdr.mcp.port=18386`，`mvn-full-final-dt.log`）：**1784 例，9F+4E = 13 失败**，仅落在 5 个既有基线/并行类（`Workspace` 6F+3E=9、`CommonBaselineGuard` 1F、`FreshDatabaseInitializer` 1F、`RegistrySpecification` mock 1F、`SegmentTemplate` 并发锁 1E；另一并发锁测试本轮通过，故比上轮 14 还少 1）。零新增回归。

### 7.2 用户报「选了不完整仍显示标准、共 2212 条」根因（用户截图实证）

- 用户截图显示数据元页有状态漏斗、勾选「不完整」（浮层未关），但列表仍全是「标准」、底部「共 2212 条」。
- 现场核查：`http://localhost:18101` 是正在运行的 Vite dev server（PID 8316，`vite.js --port 18101 --strictPort`，直接服务工作区新前端源码）；其 `/api` 经 `vite.config.ts` 默认代理到 `18001`，而 `18001`（PID `104276`，父监督器 PID `71168` 运行 `scripts/backend-supervisor.ps1`）仍运行 12 月 28 日 19:26 的**旧 jar**。
- 直接实测 `GET http://localhost:18001/api/v1/data-elements?status=INCOMPLETE&size=3` 返回 **`totalElements=2212` 且全是 `STANDARD`**；经 `18101` 代理同样返回 2212。即「新前端 dev server 代理到了未更新的旧后端」导致筛选看似无效。
- 补充交互事实：Element Plus 多选浮层需点击底部「筛选」按钮才提交（用户截图时浮层仍开）；但本次主因在旧后端忽略 `status`。
- 另查实用户活库真实状态分布：数据元 2,212 条**全部 `STANDARD`**（`INCOMPLETE` = **0**）；概念域 **1 条 `INCOMPLETE`** + 510 `STANDARD`；值域 709 条全 `STANDARD`。因此新后端下在数据元页筛「不完整」正确显示 **0 条（暂无数据）**。

### 7.3 受控部署到 `18001` / `18101` 与现场实测

- 备份（停服前）：
  - Python `sqlite3` 在线备份 API 从 `C:\Users\matri\.metadata-registry\data\metadata-registry.db` 只读备份至 `scratch/item-table-enum-header-filter/backups/20261229-192727/metadata-registry.db`，`PRAGMA integrity_check = ok`（19,382,272 字节）；同时复制 `application-local.yml`、`initialization-state.yml`；停止后复制旧 jar 至同目录 `old-app.jar`（224,566,752 字节）。路径写入 `latest-backup-dir.txt`。
- 停止：`cmd //c stop.bat`（监督器 `stop.request` + `Invoke-SupervisorStop`，非强杀）→ exit 0，`18001`/`18101` 端口均释放，旧监督器 PID `71168` 与旧 java PID `104276` 均已停止，`DataModelRepository` 的 `18102` 未受影响。
- 打包：`mvnw.cmd -pl metadata-registry-web -am package -DskipTests`（停服后无文件锁，13.9s）→ 新 fat jar **226,712,413 字节**，`Spring-Boot-Version: 3.5.0`，含 `ItemListFilters.class` 与 `ValueDomainController` 的 `dataTypeId`，jar 内 `BOOT-INF/classes/static/index.html` 与 `dist/index.html` **字节完全一致**（新 `assets/index-CIzHBROJ.js` 在包内）。
- 启动：`cmd //c start.bat` → exit 0（23.3s；`start.bat` 校验 manifest `Main-Class` 后直接复用新 jar 走 `Start-SupervisorHost`，前端经 `Start-LauncherFrontend` 拉起 `18101` `npm run dev -- --port 18101 --strictPort`）。新后端 java PID **`78116`** 与 `C:\Users\matri\.metadata-registry\restart\backend.pid.json` 的 `pid=78116` 一致（监督器 PID `111052`、前端 launcher 记录 PID `109956`），监督器与「应用并重启」托管机制完整保留。
- 现场验证（只读筛选，未改活库数据）：
  - API：`18001` 直连与 `18101` 代理结果一致且 `startup/status` `ready:true`：DE `INCOMPLETE` → `total=0` 0 行；DE `STANDARD` → `total=2212`；CD `INCOMPLETE` → `total=1`（`222333` 行，`INCOMPLETE`）；VD `N 数值型` `dataTypeId` → `total=146` 全 `N 数值型`；非法 `dataTypeId` → HTTP 400 `code=400`。
  - Playwright 现场测试 `scratch/item-table-enum-header-filter/live-18101.spec.ts`（`SMOKE_BASE_URL=http://localhost:18101`）：
    - 首轮 2/3 通过（测试 2/3 即 CD/VD 已过；测试 1 前半段 DE「不完整」=0 条空态已过，失败在选择器 `hasText:'标准'` 同时匹配「首选标准」strict violation）。改精确正则 `/^标准$/` 后 `pw-live-18101.log` **3/3 PASS（9.2s）**。
    - 截图 `live-de-filter-incomplete-0.png`（「暂无数据」「共 0 条」、状态漏斗绿色高亮）、`live-de-filter-standard.png`、`live-cd-filter-incomplete.png`、`live-vd-filter-datatype.png`（行内全 `N 数值型`）均已目视检查。
  - 内置浏览器现场实测 `http://localhost:18101/conceptual-domains`：点「按 状态 过滤」→ 勾「不完整」→ 点「筛选」→ `wait_for` 命中「共 1 条」，文本快照与视觉截图确认 1 行（`描述型` + `不完整`）、「状态」漏斗绿色激活、`共 1 条` 分页完整（截图 `builtin-live-cd-incomplete-1.png`），标签页用后已关闭。
  - 沙箱 `:18086`/`:15186` 事前已完成全量验证：Playwright API 4/4（含新增 `dataTypeId` API 项）、UI 3/3（含 `/value-domains` 数据类型动态选项与重置项），沙箱内置浏览器 `N 数值型` → 共 146 条；事后沙箱实例全部停止并确认 `18086`/`15186` 端口释放。

### 7.4 收尾复审与检查

- 独立评审代理复审追加范围：0 Critical、0 Important；Minor 仅为 OpenSpec `design.md` D8 方法参数笔误（已改为 `List<UUID>` 与实际一致）及候选拉取 20 页有界保护说明。最终明确结论：**`Ready to merge/archive? Yes`**。
- GitNexus 最终 `analyze --index-only` 后 `detect_changes(scope="all")`：无 `partial`/`truncated`（`changed_files=205` 仍为全工作区并行脏文件合计）。
- OpenSpec `validate item-table-enum-header-filter --strict` 通过，`tasks.md` 全部任务已勾。仍未 `git commit`、未 `openspec archive`，停在等待用户 `continue-archive`。`18001` 与 `18101` 保持运行新包供用户直接使用。


---

## 8. 表头筛选勾选 2 秒防抖自动应用（2026-12-29 用户指令追加）

- 用户要求：勾选筛选条件后还要点「筛选」按钮才能生效，很多用户没意识到要点；改为「如果 2 秒内没有发生新的变更筛选操作，就立即应用当前筛选条件进行过滤」。
- 当前 `item-table-enum-header-filter` 未归档，直接并入本变更（OpenSpec `proposal.md` / `spec.md` / `design.md` D9 / `tasks.md` 组 8 与 Superpowers 设计稿第 8 节均已同步，`--strict` 通过）。后端 Java 逻辑零改动。
- 技术机制（经 EP 2.8.5 源码与真实 Chrome DOM 核实）：
  - 多选浮层 teleport 到 `document.body`（`.el-popper.el-table-filter`，id 形如 `el-id-...`），勾选 `<input class="el-checkbox__original" type="checkbox" value="INCOMPLETE">` 只写 `column.filteredValue` 并发原生冒泡 `change`，不发 `filter-change`；触发按钮 `aria-controls` 等于弹层 `id`。
  - `DataTablePage.vue` `onMounted` 在 `document` 注册冒泡 `change` 监听，`onBeforeUnmount` 移除并 `clearAutoApplyState()`；仅处理本表 `$el` 内触发按钮 `aria-controls` 匹配到的弹层（多实例隔离）；`th.classList.contains(col.id)` 主匹配、`th` 索引回退取 `col.columnKey || col.id`（跳过有 `filterMethod` 的本地列）；值取弹层内 `input.checked` 的 `input.value` 数组（取消全选为 `[]`）。
  - 常量 `FILTER_AUTO_APPLY_DELAY_MS = 2000`，`autoApplyTimer` + `pendingAutoFilters`；每次勾选清旧计时重设 2000ms。抽出 `applyFilterMap`（原 `handleFilterChange` 写参/回 `page=1`/`fetchData` 带 `fetchSeq`/emit 逻辑）；`handleFilterChange` 合并 `{ ...pendingSnapshot, ...filters }`（事件值优先含 `[]` 覆盖）后一次应用并清计时；`flushAutoApply` 直接 `applyFilterMap(snapshot)`（不点原生按钮，避免空选择时按钮 `disabled` 无法提交）。`handleReset` 首行清计时与未决状态。浮层保持打开便于连续调整（已明确告知用户，可点外部收起，收起不会清除已应用条件）。
- TDD 与验证：
  - `DataTablePage.spec.ts` 新增 describe 8 用例（fake timers）：初跑曾因 Vitest 默认 EP 英文 locale 按钮文字为 `Confirm`/`Reset` 导致手动按钮匹配失败（诊断输出确认是 `Confirm` 而非 `Filter`），修正测试 helper 后重跑 **5 项自动应用用例纯功能 RED**（`debounce-red3.log`：勾选 2s 后请求未增加 `expected 1 to be 2` 等）+ 3 项手动/重置防回归用例基线通过；实现后 **22/22 全绿**。
  - 评审重点核查项「fake timers `afterEach` 先于文件级卸载执行是否遗留假时钟」：评审查 Vitest 4 源码确认 LIFO hook 顺序，并逐用例核实 8 用例结束均无未清定时器，无泄漏风险。
  - 全量 Vitest `vitest-full-debounce.log` **462/462 通过**，`npm run build` `frontend-build-debounce.log` **通过**，`dist` 同步 `static`。
  - 为使 `18001` 直连（jar 内静态）也同步新前端，做了第二次快速受控重启（前备份 `metadata-registry-before-debounce.db` `integrity_check=ok`）：`stop.bat` → `package -DskipTests`（BUILD SUCCESS，fat jar 静态 `index.html` 与 `dist` 字节一致）→ `start.bat` 全 exit 0（共约 40s）。重启后后端 PID `109824` 与 `backend.pid.json` 一致，`18001`/`18101` 均 `ready:true`。
  - 真实秒表 Playwright `debounce-live.spec.ts` 在 **`18101`（`pw-debounce-live-18101.log`）与 `18001` 直连（`pw-debounce-live-18001.log`）各 3/3 PASS**：自动触发实测间隔 `18101` 为 **2085ms / 2139ms（连续两次变更只发 1 次请求，1.2s 时断言 0 请求）/ 2137ms（dataTypeId）**，`18001` 为 **2086ms / 2112ms / 2119ms**；手动点「筛选」后 2.6s 无重复请求、顶部「重置」后 2.8s 无旧状态请求复活。全部只读 GET。截图 `live-debounce-*.png` 已落盘。
  - 内置浏览器在 `http://localhost:18101/conceptual-domains` 只点漏斗与「不完整」复选框（从不点「筛选」），页面变为 1 行「不完整」、`共 1 条` 且浮层仍保持打开勾选状态；视觉截图 `builtin-live-debounce-auto-applied.png` 已存盘核对（`wait_for` 自身显示 4ms 是因两次 MCP 调用间模型推理耗时已超过 2 秒，计时在调用间完成；精确间隔已由单进程 Playwright `Date.now()` 测得）。
- 独立复审（`resume: "agent-1"`）：0 Critical、0 Important，结论 **`Ready? Yes`**；Minor 仅整表共享防抖顺延时序的语义说明（符合用户字面语义）及文档「不重打 jar」措辞（已修正为准确描述受控重打包重启）。
- 当前仍未 git commit、未 `openspec archive`，停在等待 `continue-archive`。用户浏览器刷新一次 `18101` 即可体验勾选后 2 秒自动过滤。

## 9. 2 秒防抖等待期加载动画反馈（2026-12-29 续）

### 用户需求
> 最好进行筛选变更操作后，2秒内有一个加载动画，而不是一下子就产生数据的变化。

### 实现机制（仅改共享组件 `DataTablePage.vue`，后端零改动）
- `<el-table>` 增加 `:element-loading-text="loadingText"`（`loadingText = ref<string | undefined>(undefined)`），复用 Element Plus `v-loading` 遮罩。
- 勾选/取消复选框（`handleDocumentCheckboxChange`）：更新 `pendingAutoFilters[key]` 并重置 2000ms 防抖计时器的同时，立即设置 `loadingText.value = '筛选条件已变更，2 秒无新变更后自动筛选…'; loading.value = true;`。旧行在浅色半透明遮罩下保持不变，用户立即获得视觉反馈。
- `clearAutoApplyState()` 清计时器、清 `pendingAutoFilters` 键、重置 `loadingText = undefined`，但**不改 `loading.value`**（避免清计时与发请求之间遮罩闪断）；`flushAutoApply()` 先快照 `pendingAutoFilters` 再清理，快照非空则走 `applyFilterMap(snapshot)` → `fetchData()`（动画无缝继续到响应写入后由 `fetchData` `finally` 关闭），快照为空（如已手动筛选消费过）则显式 `loading.value = false` 兜底。
- `fetchData()` 的 `finally` 改为 `if (seq === fetchSeq && autoApplyTimer === null) loading.value = false;`：防抖期间若有在途旧请求返回，不会提前撤掉新筛选的加载遮罩。
- 浮层保持打开（teleport 到 body、z-index 高于表格 loading 遮罩），等待期与加载完成后均可继续勾选；手动点「筛选」、浮层内「重置」、顶部「重置」均取消旧计时并无缝接续加载状态；`onBeforeUnmount` 清理计时器与事件监听。

### 测试、构建与受控部署
- 单元测试 `metadata-registry-ui/src/components/DataTablePage.spec.ts` 新增 describe `DataTablePage 筛选变更等待期加载动画反馈` 5 项（假时钟 + deferred Promise，断言真实 DOM `.el-loading-mask` 可见性与文案；注意 EP 遮罩 400ms 延迟销毁，初始化后先推进 500ms 清旧遮罩，计时边界用 20+1979=1999ms 校准）：
  - RED：`scratch/item-table-enum-header-filter/loading-red.log`（5 项均因等待期 `loading` 应为 true 实为 false 失败）。
  - GREEN：该文件 **27/27 通过**（含原 22 项防抖与筛选测试）。
- 全量前端：`vitest-full-loading.log` **467/467 通过**（46 个测试文件）；`npm run build`（`vue-tsc --noEmit && vite build`）通过（`frontend-build-loading.log`），`dist` 同步至 `metadata-registry-web/src/main/resources/static/`。
- 受控部署：活库在线备份至 `scratch/item-table-enum-header-filter/backups/20261229-192727/metadata-registry-before-loading.db`（`PRAGMA integrity_check = ok`）→ `stop.bat` → `mvnw.cmd package -DskipTests` → `start.bat` 全部 exit 0（日志 `stop-loading.log` / `mvn-package-loading.log` / `start-loading.log`）。fat jar 内 `BOOT-INF/classes/static/index.html` 与 `dist/index.html` 字节一致。
- 运行状态：后端 PID **84768**（`javaw`，监督器 PID 82208 托管）与 `C:\Users\matri\.metadata-registry\restart\backend.pid.json` 一致；`18001` 直连与 `18101` 代理 `/api/v1/startup/status` 均 `ready:true`；`18086`、`15186` 无残留 LISTENING。

### 现场验证与独立复审
- **真实秒表 Playwright**（`scratch/item-table-enum-header-filter/loading-live.spec.ts`，`baseURL` 由 `SMOKE_BASE_URL` 指定）：
  - 对 `http://localhost:18101` 与 `http://localhost:18001` **各 2/2 通过**（`pw-loading-18101.log` / `pw-loading-18001.log`）。
  - 概念域勾「不完整」不点按钮：遮罩立即可见、文案含「2 秒」，200ms/1300ms 采样均无列表请求且分页总数保持 `共 511 条`；响应 ≥1800ms 返回且 `totalElements` 与 API 一致，随后可见遮罩归零、显示 `共 1 条` 与 1 行不完整数据。
  - 值域勾 `N 数值型`：响应前 **17 个采样点可见加载遮罩最小值均为 `min visible masks=1`（全程零闪烁）**，完成后行全为 `N 数值型`、总数 146。
  - 截图已目视确认：`live-loading-countdown-cd-18101.png`（724ms 处绿色旋转圆环 + 「筛选条件已变更，2 秒无新变更后自动筛选…」，旧数据变淡未变、右侧浮层在上层可继续勾选）、`live-loading-countdown-dt-18101.png`。
- **内置浏览器实测**（`http://localhost:18101/value-domains`）：
  - 只勾「数据类型」`N 数值型`、**从未点击「筛选」按钮**，`page.wait_for`（text `共 146 条`，contains）返回 `matched: true, elapsedMs: 2109`（实测约 2.11 秒自动完成过滤）。
  - 完成后截图确认：无加载遮罩残留、浮层保持打开且 `N 数值型` 勾选、行数据均为 `N 数值型`（`builtin-live-loading-done-dt-open.png`）；点击标题收起浮层后行 `VD.COM.NUM.006`–`011` 全为 `N 数值型`（`builtin-live-loading-done-dt.png`）。测试标签页 `panel-tab-27` 已关闭。
- **独立复审**：`agent-1` 严格只读复审加载状态机，确认无永久卡死路径、无闪烁路径（JS 单线程同步块保证 `clearAutoApplyState` 与 `fetchData` 间不会被 Promise `finally` 插入）、5 项新测试定时器全部清零无泄漏，结论 **Ready? Yes**（0 Critical / 0 Important）。评审所提可选 Minor（请求阶段把 `loadingText` 置回 undefined 改为显示「正在筛选…」）经评估不改：保留纯旋转图标已满足连续反馈，避免交付前引入未复验改动。
- **最终 GitNexus 检查**：`node .gitnexus/run.cjs analyze --index-only` 成功（56,950 nodes / 140,058 edges，FTS BM25 索引警告为本机常态警告不影响图谱）；`detect_changes(scope="all", repo="MetadataRegistry")` 解析首段 JSON 确认 `partial` 出现 0 次、`truncated` 出现 0 次（`changed_count=69`、`changed_files=205` 为全工作区并行未提交脏改汇总，`risk_level=critical` 同源，非本变更引入）。
- **OpenSpec 状态**：`openspec/changes/item-table-enum-header-filter/` 已同步第 9 组产物与 `tasks.md`（35/35 任务全勾），`openspec validate item-table-enum-header-filter --strict` 通过。**未归档、未 git commit，停在等待用户确认 `continue-archive` 状态。**（提醒：`static` 目录由含工作区并行改动的前端构建生成，后续若提交代码注意提交分组。）
