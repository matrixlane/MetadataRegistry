# 个人版本人账户和单人审批实施计划

**目标** 保留本人资料、稳定归属和明确自审，关闭个人版面向多用户的管理与凭证操作。
**架构** 复用启动状态的版本判定和已有账户绑定。服务端发布能力并约束操作，界面根据能力和角色分流。审批使用统一的有效规则。
**技术栈** Spring Boot、JPA、Vue、Pinia、Vitest、Playwright。
**依据** [设计稿](../specs/2026-12-28-personal-account-boundaries-design.md)和[验收清单](../../../openspec/changes/isolate-personal-account-and-approval/tasks.md)。

## 范围和审查重点

沿用当前有未提交配置及提案的工作区，测试实例使用独立目录。不得改写真实用户库或读取真实应急码。聚焦未提交版本的向导、同库多位管理员、通用维护误解绑、历史票导致自动审批、旧链接进入团队设置。

## 执行顺序

1. 在 InitWizardControllerTest、PersonalEditionAuthenticationFilterTest 先复现未提交版本及多账户问题。用已验证的 setup 版本，补足 InitWizardStatusResponse 能力和本人解析，验证初始化状态查询保持无数据库访问。
2. 用账号管理与本人接口的成对测试明确拒绝及可用范围。在服务边界检查团队能力，保护 RegistrarService、ContactService 的本人绑定。用隔离库验证个人资料、历史记录及应急码生命周期。
3. 在 RegistrationProcessServiceTest 构造旧名单、旧票和两人门槛。统一流程展示、动作、批准和驳回资格，验证自审和团队去重。
4. 用 Vitest 复现路由、设置和资料页问题，改 stores/auth.ts、router/index.ts、系统、个人资料、向导和审核视图。复跑真实路由和组件测试。
5. 运行 mvnw.cmd -pl metadata-registry-web -am test 的相关套件及前端构建。在隔离目录启动打包服务，使用 Playwright 对照八份增量规范，检查用户界面与实际业务读写。冒烟后用内置浏览器核查布局、交互和关键流程。
6. 核对导出和联邦评审，更新 README、验证记录及任务勾选，执行 OpenSpec 严格校验和 GitNexus 全量变更分析。审查差异并报告验证缺口。归档等待用户确认。
