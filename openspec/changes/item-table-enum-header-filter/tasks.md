## 1. 准备与影响分析

- [x] 1.1 确认 GitNexus 索引新鲜度并对 `DataTablePage`（`fetchData`/`handleReset`）、`ConceptualDomainService` 等 11 个 `list` 方法与 `byType` 运行 `impact` 上游影响分析（若遇 HIGH/CRITICAL 先向用户告警，`UNKNOWN` 用 Grep 核实调用方），验证 `status` 非 stale/behind 且调用方已核实
- [x] 1.2 编写 Superpowers 实施计划 `docs/superpowers/plans/2026-12-29-item-table-enum-header-filter.md`（含精确文件路径、接口签名、红绿测试步骤与隔离验证步骤，不安排未经授权的 git commit），验证文件落盘且与已确认设计一致

## 2. 后端 TDD 实现

- [x] 2.1 新增 `ItemListFiltersTest` 覆盖 `parseRegistrationStatuses` 单值/多值/空白/大小写/去重/非法值抛 `IllegalArgumentException`，先运行 `mvn test` 确认失败（类不存在），再新增 `ItemListFilters.java` 使测试通过
- [x] 2.2 新增 SQLite 集成测试 `ItemListStatusFilterIntegrationTest`（经 JPA 级联完整受管链夹具建立完整受管链设置不同 `RegistrationStatus`，另含无受管链条目），覆盖单状态、多状态、`type`+`status`+`q` 组合、分页跨页与 `totalElements`、未传状态兼容、无状态条目不混入、无 SQLite 64 表连接异常；先运行确认失败（方法不存在），再实现 `byRegistrationStatuses` 与新 `list` 重载使测试转绿
- [x] 2.3 在 `ItemListStatusFilterIntegrationTest`（或 MockMvc 控制器测试）补充非法 `status` 返回 HTTP 400 与 `BAD_REQUEST`、概念域/值域 `type` 逗号多值与 `ENUMERATED` 兼容断言，先确认失败再接入 11 个 Controller（新增可选 `String status` 参数）与 11 个 Service 委托重载使测试通过
- [x] 2.4 运行既有 `ItemKeywordIdentifierSearchIntegrationTest` 及相关 Service/Controller 测试（使用 Maven `mvn test` 生命周期、单类或明确 `-Dtest` 列表），验证保留的旧 `list(...)` 重载全部兼容、零新增失败

## 3. 前端 TDD 实现

- [x] 3.1 在 `metadata-registry-ui/src/components/DataTablePage.spec.ts` 新增远程表头筛选用例（单值/多值逗号拼接、自动回第 1 页即 `page: 0`、空数组移除参数、多列+关键词叠加、翻页/排序保留筛选、顶部重置清空表头与排序且仅一次请求），先运行 Vitest 确认失败，再修改 `DataTablePage.vue` 与 `types/common.ts` 使测试转绿
- [x] 3.2 新增 `metadata-registry-ui/src/constants/registrationStatus.ts`（导出 `REGISTRATION_STATUS_VALUES` 与选项构造函数），新增 `ConceptualDomainList.spec.ts`（或扩展既有测试，实际统一放入 `src/views/enumHeaderFilters.spec.ts` 避免触碰并行改动的 `ValueDomainList.spec.ts`）断言概念域类型/状态列 `columnKey`、`filters` 文案与取值正确且无 `filterMethod`，先确认失败再实现通过
- [x] 3.3 在值域及剩余 9 个列表视图接入对应 `column-key` 与 `:filters`（上下文、命名规范补 `prop="meta.registrationStatus"` 及稳定 `column-key="status"`），补充参数化列配置 Vitest 断言全部 11 页均满足规范且未设置 `filter-method`，运行 Vitest 全部通过
- [x] 3.4 在 `metadata-registry-ui` 运行 `npm test`（Vitest 全量）与 `npm run build`（`vue-tsc --noEmit && vite build`），验证全部通过且无 TS 编译错误

## 4. 规范校验与图谱变更检查

- [x] 4.1 运行 `openspec validate item-table-enum-header-filter --strict` 与 `openspec status --change item-table-enum-header-filter --json`，验证严格校验通过且规划产物 `isPlanningComplete: true`
- [x] 4.2 索引刷新后运行 GitNexus `detect_changes(scope="all")`，确认响应不含 `partial: true` 或 `truncated: true`，并用 `git diff --stat` 与逐文件 `git diff` 核实本变更改动与并行未提交改动无覆盖

## 5. 隔离环境冒烟与实际浏览器验证

- [x] 5.1 在 `scratch/item-table-enum-header-filter/` 准备独立 SQLite 副本库与隔离后端实例（独立端口如 `18086`，个人版免登录，不触碰 `18001` 活库），启动独立前端服务（Vite 或隔离静态产物指向该后端），验证实例就绪
- [x] 5.2 编写并运行 Playwright API 冒烟测试（断言概念域/数据元等 `?status=INCOMPLETE` 返回每行状态匹配、`totalElements` 与全量中实际计数一致、多值与 `type` 组合过滤正确、非法 `status` 返回 400），全部 PASS 并记录路径与输出
- [x] 5.3 编写并运行 Playwright UI 冒烟测试（在概念域页点击状态列表头筛选图标、勾选 `INCOMPLETE` 对应标签、确认筛选、断言行状态与分页总数与请求 URL 参数、叠加类型筛选、单列重置与顶部重置恢复），全部 PASS 并保存截图
- [x] 5.4 使用内置浏览器 `mcp__desktop_browser__run` 在隔离实例上实际打开概念域（及抽查数据元）页面，检查漏斗图标与浮层布局、勾选/确认/取消/顶部重置交互和筛选后表格展示并截图记录实际结果

## 6. 代码审查、文档同步与汇报

- [x] 6.1 检查 `README.md` 与 `docs/architecture/ARCHITECTURE.md` 是否涉及列表筛选能力说明，如需更新则仅做增量修改并保留既有未提交内容，验证 Markdown 内容准确
- [x] 6.2 使用独立评审代理对 `item-table-enum-header-filter` 变更足迹、规范符合性（OpenSpec spec/design、正交链与 SQLite 约束、TDD 覆盖、并行改动保护）做代码审查，核实并修复全部成立的 BLOCKER/MAJOR 问题后重跑相关测试与验证
- [x] 6.3 更新 `.superpowers-memory/CURRENT_STATE.md`（增量插入本变更条目）与新增 `.superpowers-memory/session-journal/2026-12-29-item-table-enum-header-filter.md`，向用户汇报实现、测试路径与实际结果及审查结论，提示回复 `continue-archive` 执行归档

## 7. 值域「数据类型」列表头筛选追加（用户确认「补上」）

- [x] 7.1 同步 OpenSpec `proposal.md`、`spec.md`、`design.md`、`tasks.md` 与 Superpowers 设计稿第 6 节，验证 `openspec validate item-table-enum-header-filter --strict` 通过，且编辑前完成 GitNexus `impact` 与 `status` 新鲜度核对
- [x] 7.2 后端 TDD：先在 `ItemListFiltersTest` 与 `ItemListStatusFilterIntegrationTest` 写 `parseDataTypeIds` 及 HTTP `dataTypeId`（单值/多值/与 `type`+`status`+`q` 组合/跨页 `totalElements` 精确/未传兼容/非法 UUID 400）失败测试并运行确认失败，再实现 `parseDataTypeIds`、`ValueDomainService` 5 参重载与 `byDataTypeIds`、`ValueDomainController` 参数接入使测试全绿，并跑相关既有回归确认零破坏
- [x] 7.3 前端 TDD：先在 `src/views/enumHeaderFilters.spec.ts` 为值域「数据类型」列补动态选项、无 `filterMethod`、`columnKey="dataTypeId"` 与触发筛选透传 `dataTypeId` 的失败测试并确认失败，再修改 `ValueDomainList.vue` 接入列属性与 `onMounted` 动态加载 `dataTypeApi` 选项使测试通过
- [x] 7.4 运行前端全量 Vitest 与 `npm run build` 通过后同步 `dist` 到源码 `static`；运行后端相关回归与全量后端回归（`-Dmdr.mcp.port=18386` 避开本机 18201 占用），核对无新增失败
- [x] 7.5 重启隔离副本环境（`:18086` + `:15186`）并在 `/value-domains` 执行 Playwright API/UI 冒烟与内置浏览器实际交互验证（含「数据类型」选项文字与标签一致、筛选后行标签与分页总数、叠加/重置恢复），保存截图与日志并停止隔离实例确认端口释放；另经 `stop.bat`/新 fat jar/`start.bat` 受控部署至用户 `18001` 与 `18101` 并通过现场只读 Playwright 与内置浏览器实测
- [x] 7.6 刷新索引运行最终 `detect_changes` 确认无 `partial`/`truncated`；请独立评审代理复审追加变更并闭环成立问题；更新 `.superpowers-memory` 与计划验证记录，向用户汇报并继续停在 `continue-archive` 前

## 8. 表头筛选勾选 2 秒防抖自动应用（用户明确指令）

- [x] 8.1 同步 Superpowers 设计稿第 8 节与 OpenSpec `proposal.md`、`spec.md`、`design.md`、`tasks.md`，验证 `openspec validate item-table-enum-header-filter --strict` 通过；确认代码索引新鲜（未改动后端代码）
- [x] 8.2 前端 TDD：在 `DataTablePage.spec.ts` 用 fake timers 先写失败测试（2 秒内不发请求满 2 秒发 1 次且参数正确、2 秒内连续变更重计时只发一次、勾选后关闭浮层仍生效、手动点筛选立即生效且后续 5 秒不重复请求、2 秒内点顶部重置与浮层重置取消旧计时、多实例隔离与卸载取消），运行 Vitest 确认新用例 RED，再在 `DataTablePage.vue` 实现防抖监听/清理/合并逻辑使测试全绿
- [x] 8.3 运行前端全量 Vitest 与 `npm run build`（`vue-tsc` + `vite build`）确认全过并同步 `dist` 到源码 `static`（纯前端改动；另经一次受控 `stop.bat`/package/`start.bat` 同步打包产物使 `18001` 直连页也加载同一前端）
- [x] 8.4 在真实 `http://localhost:18101`（只读筛选，不写库）用 Playwright 以真实计时器（非 fake timers）验证勾选「不完整」不点任何按钮、等待约 2 秒自动发请求并完成过滤/分页更新、连续勾选重计时、手动点「筛选」不重复请求、顶部重置后 2 秒不复活；并用内置浏览器 `mcp__desktop_browser__run` 在 `18101` 实际页面验证布局与自动过滤交互并截图
- [x] 8.5 请独立评审代理复审防抖自动应用变更（重点查计时器泄漏、手动/自动重复请求、空选择取消、多实例隔离与 `document` 监听清理），闭环成立问题后运行最终 `detect_changes` 确认无 `partial`/`truncated`、更新 `.superpowers-memory` 与计划验证记录，向用户汇报并停在 `continue-archive` 前

## 9. 防抖等待期加载动画反馈（用户指令）

- [x] 9.1 同步 OpenSpec `proposal.md`、`spec.md`、`design.md` D10、Superpowers 设计稿第 9 节与 `tasks.md`；验证 `openspec validate --strict` 通过并完成编辑前 GitNexus 新鲜度/`impact` 核查
- [x] 9.2 前端 TDD：先在 `DataTablePage.spec.ts` 写假时钟+deferred Promise 失败测试（勾选瞬间加载遮罩与提示出现、2 秒内不发请求不更新行且动画持续、请求未返回动画仍在、响应写入后动画消失、连续变更动画不闪断、手动筛选/顶部重置平滑衔接且取消旧计时、空选择/请求结束不卡死），确认 RED 后修改 `DataTablePage.vue` 使测试全绿且原有防抖测试不破
- [x] 9.3 运行前端全量 Vitest 与 `npm run build` 通过后同步 `dist` 到源码 `static`，并经一次受控 `stop.bat`/package/`start.bat`（前做活库热备）同步 jar 内静态资源使 `18001` 直连与 `18101` 一致
- [x] 9.4 在真实 `http://localhost:18101`（及抽查 `18001`）用 Playwright 真实计时验证勾选后立即出现加载动画（截图存证倒计时中动画画面）→ 动画持续至约 2 秒请求完成 → 数据更新后动画消失；并用内置浏览器在 `18101` 实测并截图确认加载反馈与交互体验
- [x] 9.5 独立评审代理复审加载状态机（防卡死、防闪烁、并发/计时器边界），刷新索引运行最终 `detect_changes` 无 `partial`/`truncated`，更新记忆与计划验证记录，向用户汇报并停在 `continue-archive` 前
