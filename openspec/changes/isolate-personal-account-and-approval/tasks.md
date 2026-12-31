## 1. 确认影响范围与初始化行为

- [x] 1.1 核对 GitNexus 索引，对拟修改符号逐一分析上游影响，记录实际调用者、执行流程和风险。对 UNKNOWN 补查引用，高风险在编辑前告知。
- [x] 1.2 先写双版本失败用例，再实现统一版本能力查询。断言版本未知、重置和恢复连接时不开放团队专属功能，启用本地状态记录时状态查询不访问数据库。
- [x] 1.3 调整向导会话分支，以启用 bootstrap 的真实 setup、abort、重试、commit 顺序验证个人版仅一个本人账户、不签发令牌，团队版仍能设密。

## 2. 保留本人身份与成果归属

- [x] 2.1 固定隐式主体选择，测试预置 admin、唯一回退、多候选、缺失和旧令牌场景，断言不误选、不新增、不删除账户。
- [x] 2.2 验证本人资料、头像及身份维护。集成测试覆盖首次补齐 Individual、改名、切换默认注册人员和重启，核对账户 ID、历史提交人、主管及机构引用。
- [x] 2.3 统一联系人和注册人员维护约束。测试通用入口缺省账号字段不会解绑、不可单独删除机构下的本人身份，普通联系人维护和合法机构级联仍可用。
- [x] 2.4 限制跨账户批量配置、转移绑定和命名空间访问授权管理。双版本测试核对个人版拒绝且无写入，团队版按原资格执行。

## 3. 关闭个人版登录与其他用户管理

- [x] 3.1 统一限制账户列表、增删改、审核、注册和注册设置。接口测试验证 403、公开注册状态恒为 false、历史配置不变及团队版注册开关有效。
- [x] 3.2 停止个人版登录、改密、临时密码重置及令牌签发。断言登录时间、密码与改密标志不变，本人资料及头像读写继续成功。
- [x] 3.3 仅在团队版就绪后初始化应急码。在隔离目录测试版本未知、个人版启动、团队版首次初始化及重启时的文件行为，不读取或改动真实应急码。

## 4. 统一个人版自审规则

- [x] 4.1 为流程详情、可执行动作、进度、工作空间及批准和驳回共用版本规则。测试指定名单、多人门槛与旧票，验证个人版显示单人待审且查询不改写规则。
- [x] 4.2 测试自提交后仍待审，显式批准一次生效、驳回作废旧票、重复请求不重复迁移，缺少有效注册人员或必填项时保持原状态。
- [x] 4.3 回归团队版真实两人计票。验证一人未达门槛、重复批准不增加票数、第二位合格人员批准后生效并清理记录。

## 5. 调整个人版界面

- [x] 5.1 统一路由、菜单和页面加载规则。用实际路由测试个人版系统首页、用户管理直达与旧地址均进入数据库设置，不发起用户管理和注册策略请求，团队版管理员和普通用户分流正常。
- [x] 5.2 更新“我的”、向导和恢复出厂提示。组件测试验证本人可编辑资料、头像及默认身份，无登录状态和密码入口，两版恢复出厂确认方式不变。
- [x] 5.3 更新审批展示，组件测试验证个人版不提示多人计票、保留明确批准和驳回，团队版正确显示审核集合与原进度。

## 6. 验收与交付

- [x] 6.1 在隔离个人库创建、提交、自审并导出成果，核对现有快照中的主管联系人和提交组织。用无同名账号的团队副本回归合并评审，核对无凭证传输、无自动账号绑定。
- [x] 6.2 运行后端相关模块测试、前端 Vitest、构建和双版本冒烟，记录命令和结果，覆盖工作空间、多机构、联邦与 MCP 既有路径。
- [x] 6.3 同步中文 README 和受影响的架构说明，核对文档与实际页面。执行 OpenSpec 严格验证和 GitNexus 全量变更分析，确认无截断或部分结果，汇总待评审差异。

## 验证记录（2026-12-28）

### 自动化测试与构建

- 后端：在独立构建目录 `scratch/personal-boundaries/build` 执行 `./mvnw.cmd -o -f scratch/personal-boundaries/build/pom.xml -pl metadata-registry-web -am -Dtest=<28 个相关测试类> -Dsurefire.failIfNoSpecifiedTests=false package`，结果 293 项通过、0 失败、0 错误，可执行 jar 打包成功（日志：`scratch/personal-boundaries/final-package.log`）。
- 审查补充修复：`SystemController` 四个 `/system/settings/*` 注册策略读写端点在控制器边界校验 `USER_MANAGEMENT`（403），公开 `/auth/allow-registration` 保持 200 且个人版恒为 `false`；通用 `ContactService.update` 在个人版保留已绑定联系人的 `individualId` 不被缺省清空。补充测试后 `SystemControllerTest` 与 `FactoryResetServiceTest` 19 项通过，最终 jar 在隔离个人库 HTTP 冒烟通过。
- 前端：`npm run build` 通过（`vue-tsc --noEmit` + `vite build`）；`vitest run --maxWorkers=4` 44 个文件、420 项测试全部通过（含 2 项连接探测失败清除旧能力的回归用例）。
- 静态与规范检查：`openspec validate isolate-personal-account-and-approval --strict` 通过；`git diff --check` 退出码 0。

### Playwright 冒烟（隔离目录与独立端口）

- 测试文件：`metadata-registry-ui/e2e/personal-account-boundaries.spec.ts`，通过独立 Playwright 配置指向 `http://127.0.0.1:19372`（代理至 `127.0.0.1:19371` 个人版隔离实例），2/2 通过。
- 个人版：未携带令牌与携带旧令牌均使用固定本人 `admin`（UUID `376679b4-713a-474a-ae8b-01d1568ab445`），账户列表、增删改、禁用、审核、重置密码、登录、改密、注册、注册策略读写、命名空间权限管理、批量联系人分配均返回 403；`/auth/allow-registration` 返回 `false`；个人版目录未生成 `emergency-code.txt`。
- 启用 `app.bootstrap.enabled=true` 的真实向导链路：`status` 未初始化时 `capabilities=[]` 且不查库，完成数据源确认、`setup`（不签发令牌）、`abort`、重试 `setup`、`commit` 后仅有一个本人账户，重启后 ID 保持不变。
- 本人资料与多机构身份：补齐 Individual、改名、邮箱与职务保存、头像上传/读取/删除、新增第二注册机构、切换默认注册人员并复原均通过；本人绑定和提交/主管引用保持，通用联系人缺省 `individualId` 不再清空本人 Individual。
- 单人审批与旧规则：自提交后进入待审核（`RECORDED` / `PROVISIONALLY_QUALIFIED`），显式批准后变为 `QUALIFIED`，重复批准返回 400（`1121`）。库中预置 `AT_LEAST 3`、`SELECTED_REGISTRARS` 和未生效旧票后，流程视图仍显示 `ANY_ONE` 单人待审，本人批准后迁移生效且旧票清零，原规则表的 `quorum_count=3`、`approver_mode=SELECTED_REGISTRARS` 未被改写。
- 工作空间修复：原代码将业务 `itemId` 传给需要 `administeredItemId` 的批准、驳回和申请合格接口，已改为传 `administeredItemId`，并经 `WorkspaceControllerTest` 与浏览器实测验证。
- 团队版对照：管理员 `review-admin` 可进入 `/system/users`，普通用户 `regular-member` 访问该地址被重定向至 `/dashboard`。`RECORDED→QUALIFIED` 设为至少 2 人通过后，第一人批准显示 1/2，重复批准返回 `1122`，第二人批准后生效并清空审批记录。
- 向导成果合并评审：个人版自审成果经 `POST /federation/bundles` 导出（修复了 `GlobalNamespaceService` 新建全局命名空间时 `IdentifierStrategyConfig.createdAt` 未赋值导致导出的 500）。快照保留主管联系人（`contactId`、姓名“林清（本地）”）和提交组织，不含密码、令牌或本地账户 ID。导入到将 `admin` 改名为 `receiver-owner` 且无同名账户的团队副本 `19376` 后，状态为 `SUBMITTED`，`start-review` 后为 `UNDER_REVIEW`，账户列表和绑定联系人数前后不变。

### 内置浏览器（in-app browser）

- 在 `http://127.0.0.1:19372/my-profile` 检查布局与交互：隐藏登录信息、恢复“资料完整度”卡片，关联机构的本人注册人员显示“编辑”和“设为默认”，不再显示会被拒绝的“删除”按钮；保存职务后显示“保存成功”。
- 在 `/system` 与 `/system/users` 验证自动进入 `/system/datasource`，左侧仅有“数据库设置”和“危险区域”，数据源页排版正常。
- 在 `/workspace` 切换到“待审核”，点击“批准”后提示“批准已记录”，待审核数量由 1 变为 0，表格显示“暂无数据”。

### 图谱与审查说明

- GitNexus 索引已重建成功（39,253 节点、83,973 边）。编辑前对主要改动符号执行了 `impact` 上游分析，对 `UNKNOWN` 用源码与文本搜索补查；`isNewUserRequireAudit`、前端初始化状态函数和资料页测试夹具的 HIGH/CRITICAL 风险均已告知用户，并以聚焦及全量测试复核。
- `detect_changes({scope: "all"})` 返回无 `partial: true`、无 `truncated: true`，报告 80 个变更文件、172 个变更符号、103 个受影响流程，`risk_level=critical`。该结果包含当前共享工作区内未提交的并行改动（WS 元数据语义治理、默认端口由 8081/5173/8082 改为 18001/18101/18201 等），本次交付未回退或修改这些无关改动的归属。
- `docs/architecture/ARCHITECTURE.md` 标注为 GitNexus wiki 自动生成且勿手工改写，本次未改变模块清单，故未手工改写该文件。OpenSpec 尚未归档，等待用户确认 `continue-archive`。
