# 个人版本人账户与单人审批

## 范围

用户确认个人版需要本地本人账户承载个人资料与成果归属，账号不用于鉴权。不管理其他用户，允许本人审批自己的产出，无需联合审批。设计稿见 docs/superpowers/specs/2026-12-28-personal-account-boundaries-design.md。

## 核对结果

- 评审阶段已有 32 项前端测试通过。隔离路由验证发现个人版仍能进入用户管理和注册设置。未修改业务代码或用户数据。
- 合并快照使用 AdministeredItemExport，可携带主管联系人和提交组织。没有据此假设跨库账户自动匹配。
- 默认审核规则为 ANY_ONE。需要验证存量审批规则、审批操作和进度展示一致性。
- 初始化时 setup 读取的状态记录可能尚未写入版本，测试应覆盖启用 bootstrap 时的真实时间顺序。

## 设计确认与规范

用户确认书面设计。已完成 isolate-personal-account-and-approval 的提案、设计、8 份增量规范及 19 项任务。openspec validate isolate-personal-account-and-approval --strict 通过。OpenSpec 的 done 仅表示文档就绪。

## 实现与审查结果（2026-12-28）

已完成 `isolate-personal-account-and-approval` 全部 19 项任务开发与验证，尚未提交、尚未归档。

- 后端新增 `EditionCapability` 统一版本能力判定（未初始化或版本未知为空集合，个人版仅 `OWN_PROFILE`），`AccountRepository.personalOwner()` 优先预置 `admin`、缺失时仅回退唯一 SUPER_ADMIN，多候选或缺失返回 409。
- `AccountController` 与账户、凭证、注册策略、跨账户分配、命名空间授权接口均做团队能力拦截。应急码改由团队版 commit 后与启动就绪后按需初始化。`TeamCredentialInitializer` 处理团队库重启补齐。
- 审批在流程详情、可执行动作、工作空间、批准与驳回复用 `personalApproval()` 和 `isQualifiedApprover(..., personal)`。个人版显式自审一次生效并清理旧票，不改写规则表。
- 修复了工作空间前端误传 `itemId` 的既有缺陷、连接探测失败残留旧团队能力、个人版资料页空白左栏与误导性删除按钮、联邦导出全局命名空间策略缺少 `createdAt` 导致 500。
- 审查阶段补充了 `/system/settings/*` 四个注册策略端点的控制器层 403 边界，以及通用联系人编辑缺省 `individualId` 不清空本人 Individual 的保护。
- 验证：后端相关测试 293 项通过；前端 Vitest 420 项通过，`npm run build` 通过；新增 Playwright 冒烟 2/2 通过；内置浏览器验证资料保存、系统菜单、自审通过；无同名账户团队副本导入评审通过。`openspec validate --strict` 与 `git diff --check` 通过，GitNexus `detect_changes(all)` 无 partial/truncated。

## 下一步

向用户汇报评审与验证结果。按项目规则等待用户明确确认 `continue-archive` 后再执行 OpenSpec 归档。归档前提交代码时也需先确认与并行工作区改动（WS 语义治理、默认端口调整等）的提交边界。
