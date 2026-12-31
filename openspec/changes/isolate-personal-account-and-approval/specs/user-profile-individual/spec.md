## MODIFIED Requirements

### Requirement: "我的"界面联系人身份管理区

“我的”界面 SHALL 对个人版本人和团队版已登录用户开放。保留自建联系人新增、编辑和按规则删除，默认身份 MUST 仅可设为 Registrar。注册人员编辑入口 SHALL 支持 Role、Individual、Organization 关联，允许清空 Role，禁止清空 Individual 与 Organization。身份删除遵守 contact-identity-management 的版本规则。

#### Scenario: 普通用户管理联系人身份

- **WHEN** 团队用户打开“我的”并维护普通联系人
- **THEN** 可维护本人联系人，普通联系人不能设为默认注册人员

#### Scenario: Registrar 行可编辑角色但不可删除

- **WHEN** 个人版用户编辑仍隶属于现存注册机构的本人注册人员
- **THEN** 可修改角色和有效的个人、组织关联，不能单独删除该身份，团队版按既有删除规则执行

## ADDED Requirements

### Requirement: 本人资料与工作交付物的连续性

个人版 SHALL 提供本人资料、头像、联系方式和治理身份维护。页面 MUST NOT 呈现登录用户名、最后登录、密码或登录状态。资料修改 MUST 保留账户标识、现有绑定、成果提交记录、主管记录和注册机构归属，不得根据姓名变更转移归属。

#### Scenario: 首次完善资料并再次编辑

- **WHEN** 本人首次保存资料，随后修改姓名、联系方式和头像并重启
- **THEN** 按既有规则复用或创建 Individual 并补齐缺失关联，账户标识不变，更新的资料可读，既有成果仍可追溯，未填写姓名时可提示完善

#### Scenario: 交付已登记主管联系人及提交组织的成果

- **WHEN** 个人版生成该成果的现有联邦合并包
- **THEN** 快照保持已登记主管联系人和提交组织，不用当前操作人覆盖原始归属，不包含登录凭证，不要求团队端存在同名账户
