## Purpose

定义针对 WS/T 363-2023《卫生健康信息数据元目录》与 WS/T 364-2023《卫生健康信息数据元值域代码》基准数据之外全部衍生元数据（值域、概念域、计量类/维度/计量单位、对象类/特性/数据元概念、标准勘误档案及四端同步产物）的 ISO/IEC 11179 语义治理、命名规范、标识体系、正交受管链闭环与验收契约。

## ADDED Requirements

### Requirement: 标准本体忠实保真与强制勘误档案留痕
系统与基准数据管线 MUST 100% 忠实保留从 WS/T 363-2023 导入的 2,212 条数据元（`DE*`）本体（标识符、名称、定义、参考文档关联、指称-定义配对及原 UUID）与从 WS/T 364-2023 导入的 300 条值域代码（`CV*`）本体（标识符、名称、全部允许值编码与值含义及原 UUID），MUST NOT 擅自改写标准本体文案。凡因标准原文印刷错字、OCR 污染、单位符号分裂、跨标准缺失引用或导入附加元属性错标而必须更正或规避之处，MUST 登记至永久勘误档案 `docs/data-governance/ws-2023-errata-archive.md` 并写明必须更正的理由，同时在涉及更正条目的受管项 `explanatory_comment` 中标注对应勘误编号以形成双向可追溯记录。

#### Scenario: WS/T 363 与 WS/T 364 标准本体零非勘误漂移
- **WHEN** 语义治理管线完成金库重建并运行本体保真核验
- **THEN** 全部 2,212 条 `DE*` 的标识符、中文名称、中文定义与标准核验基线逐条一致，全部 300 条 `CV*` 的标识符、名称与允许值/值含义集合与标准核验基线逐条一致，零非勘误漂移

#### Scenario: 导入附加元属性与原文错漏经勘误档案双向留痕
- **WHEN** 297 条 WS/T 364 `CV*` 的导入附加数据类型由 `S2` 修正为 `S3`、8 处衍生值域格式 OCR 错字（如 `Nl`、`N3,l`、`N4,l`、`AN.10`）被修正、以及 3 条缺失 CV 引用的 DE 与原文错字被登记
- **THEN** 每一项变更均在 `docs/data-governance/ws-2023-errata-archive.md` 具备唯一编号 `ERRATA-WS2023-NNN`、原文摘录与必须更正理由，且库内对应受管项 `explanatory_comment` 含对应勘误编号

### Requirement: 衍生值域全量语义归并与 ISO/IEC 11179 命名规范
全部非 WS/T 364 来源的衍生值域 MUST 按语义领域、法定计量单位与表示格式实施归并，消除 1:1 数据元私有克隆，并遵循 ISO/IEC 11179-5 命名原则：衍生值域名称 MUST NOT 以「值域」结尾，MUST NOT 叠加「代码值域」或「编码值域」，MUST NOT 携带隶属于数据元或对象类的业务场景/角色前缀（如「新生儿」「父亲」「母亲」「入院诊断」），且每条衍生值域 MUST 具备非空中文定义。对于外部标准代码表，MUST 按语义区分标准内正交子表与子集（例如 `GB/T 15657` 拆分为中医病名代码与中医证候代码、`GB/T 14396` 区分全集与 R 编码子集、职业病目录区分全集与尘肺类别子集、`ICD-O-3` 与 `TNM 分期` 保持独立）；对于内联枚举值域，完全同码同义集合 MUST 归并，但码值顺序相反的枚举集合（码值倒置）MUST NOT 在值域层强行合并。

#### Scenario: 外部标准重复值域按语义归并且正交子表不误合
- **WHEN** 治理完成后查询 `GB/T 2261.1`、`GB 3304`、`GB/T 4761`、`GB/T 2659`、`GB/T 6565`、`GB/T 15657` 与 `GB/T 14396` 对应的衍生值域
- **THEN** 5 条生理性别数据元共享同一个「生理性别代码」值域、5 条民族数据元共享同一个「民族类别代码」值域、7 条家庭关系数据元共享同一个「家庭关系代码」值域；`GB/T 15657` 分别归并为「中医病名代码」（12 DE）与「中医证候代码」（11 DE）两个值域；`GB/T 14396` 区分主值域与 R 编码子集值域

#### Scenario: 内联枚举同码同义归并而码值倒置严格分立
- **WHEN** 治理完成后检查全部内联枚举衍生值域
- **THEN** 全库不存在两组完全同码同义的重复枚举值域（如 9 条 `1=正常,2=异常` 归并为 1 条，`I 期`/`Ⅰ期` 字符变体归并为 1 条），同时码值倒置组（如 `1=阴性,2=阳性` 与 `1=阳性,2=阴性`）保留为两个独立值域并共享同一个概念域

#### Scenario: 通用描述型值域按方案 A 全面归并且命名洁净
- **WHEN** 治理完成后审计全部衍生值域名称、定义、格式与复用情况
- **THEN** 293 条布尔型数据元共享 1 个布尔值域、96 条 `D8` 日期共享 1 个日期值域、55 条 `DT15` 共享 1 个日期时间值域，`S1` 结构化字符/通用文本与 `N` 数值型按语义领域、单位与格式归并；全库衍生值域中以「值域」结尾数 = 0、空定义数 = 0、格式 OCR 错字数 = 0

### Requirement: 概念域去表示层污染、跨表示聚合与计量三元闭环
全部概念域（含对应 WS/T 364 `CV*` 与对应衍生值域的概念域）MUST 表达独立于表示形式的抽象概念：概念域名称 MUST NOT 包含「值域」「代码」「代码表」「编码」「标志」「（计量单位）」等表示层术语或单位符号；每条概念域 MUST 具备非空中文定义；全库 MUST NOT 存在无任何值域与数据元概念引用的孤儿概念域。语义相同但表示不同的值域（包括代码与名称成对数据元、日期与日期时间、码值倒置枚举、同量纲不同计量单位、值含义完全相同的 `CV*` 对）MUST 汇聚共享同一个概念域。全部 `LocalEnumeratedConceptualDomain` MUST 具备完整的 `value_meaning_set` 关联。全部定量数值概念域 MUST 关联规范 `Dimensionality`（维度），全部定量数值值域 MUST 关联规范 `UnitOfMeasure`（计量单位），且满足 ISO/IEC 11179-31 §7.4.5.3 约束：每个 `UnitOfMeasure` 关联至少一个 `MeasureClass`，且任意带计量单位的值域与其概念域维度之间的 `MeasureClass` 交集非空。

#### Scenario: 概念域名称零表示层污染且孤儿概念域清除
- **WHEN** 治理完成后扫描全库全部概念域记录
- **THEN** 概念域名称中含「值域」「代码」「代码表」「编码」「标志」或括号内计量单位的条数为 0，空定义概念域为 0，原孤儿概念域 `CD-VD04.01.034.00` 已清除，全库孤儿概念域为 0

#### Scenario: 跨表示值域共享同一概念域且枚举概念域补全值含义集合
- **WHEN** 检查 49 对代码/名称数据元、12 对日期/日期时间数据元、4 组码值倒置枚举、同量纲多单位数值（如 `元`/`万元`、`cm`/`mm`）及 `CV05.01.001`/`CV05.10.037`、`CV09.00.217`/`CV09.00.218`
- **THEN** 上述每组对应值域均指向同一个概念域，且全部 `LocalEnumeratedConceptualDomain` 均通过 `value_meaning_set` 完整关联其值含义

#### Scenario: 计量类、维度与计量单位满足 §7.4.5.3 非空交集不变式
- **WHEN** 校验全库全部带 `unit_of_measure_id` 的值域及其关联概念域的 `dimensionality_id`
- **THEN** 所有计量单位符号均已清洗为统一法定符号（无 `ptmol/L`、`µ`/`μ` 分裂或全角 `％`），每个计量单位至少关联一个 `MeasureClass`，且值域计量单位与概念域维度的 `MeasureClass` 交集 100% 非空

### Requirement: 全库数据元概念、对象类与特性体系及多跳一致性
系统基准数据 MUST 为全部 2,212 条 WS/T 363-2023 数据元建立完整的对象类（`ObjectClass`）、特性（`Property`）与数据元概念（`DataElementConcept`）体系，并清理活库遗留的 94 条未闭环姓名族实验数据与孤立对象类。对象类 MUST 按稳定业务实体克制建模，MUST NOT 为单一业务动作角色建立碎片化对象类；特性 MUST 剥离表示词；每条数据元概念 MUST 同时关联有效的 `object_class_id`、`property_id` 与至少一个 `conceptual_domain_id`（经 `data_element_concept_domain`）。语义相同仅表示形式不同的数据元（如代码/名称对、日期/日期时间对）MUST 共享同一个数据元概念。全部关联了值域的数据元（2,209 条）在多跳概念域一致性核查中 MUST 100% 判定为 `CONSISTENT`（即 `DE → VD → CD` 属于 `DE → DEC → CD` 集合）。

#### Scenario: 全库 2,212 条数据元完整覆盖且无孤立概念组件
- **WHEN** 治理完成后核查 `data_element`、`data_element_concept`、`object_class`、`property` 与 `data_element_concept_domain`
- **THEN** 2,212 条数据元 100% 关联至有效 `data_element_concept_id`，全部 DEC 100% 具备 `object_class_id`、`property_id` 与 `data_element_concept_domain`，孤立 `ObjectClass` 数为 0，孤立 `Property` 数为 0

#### Scenario: 跨表示数据元共享同一 DEC 且多跳核查零不一致
- **WHEN** 通过系统关联分析服务核查 `data-element-meaning`、`data-element-domain`、`data-element-concept-domain`、`value-domain-meaning` 及 `CD_MISMATCH` 模式
- **THEN** 同语义的代码/名称与日期/日期时间数据元共享同一 DEC，全部 2,209 条带值域数据元的多跳概念域一致性 100% 为 `CONSISTENT`，`MISMATCH` 为 0

### Requirement: 独立语义化标识符与正交受管链闭环
全部新增与归并后的共享衍生实体（衍生值域、概念域、衍生允许值、计量类、维度、计量单位、对象类、特性、数据元概念）MUST 启用独立于单条数据元 4 段码的语义化标识符（归属 `ws-` 命名空间，全局唯一），并采用确定性 UUIDv5 生成主键。所有已标识衍生条目 MUST 严格遵循 ISO/IEC 11179-3:2023 §9.4.1.2 与实体继承规则，完整建立 `item`（及 `Concept` 子类对应的 `concept` 基行）、`registered_item`、`administered_item`（标注衍生 `origin`）、`registration_state`（`STANDARD`、`effective_date = 2024-04-01`）、`scoped_identifier`、`scoped_identifier_lifecycle`（`PUBLISHED`）及主管/提交记录闭环；所有 UUID 均按 16 字节 BLOB 存储、所有时间戳均按 epoch 毫秒 INTEGER 存储。

#### Scenario: 独立标识符零沿用 DE 4 段码且正交闭环零违例
- **WHEN** 运行受管链闭环校验、全表外键子集校验与存储类型校验
- **THEN** 全库衍生值域/概念域不再出现借用单条 DE 4 段码的 `VD<aa.bb.ccc.dd>` 或 `CD-VD<aa.bb.ccc.dd>`，已标识未受管条目数为 0，`Concept` 子类缺失基行数为 0，全表 FK 违例数为 0，时间戳 TEXT 残留数为 0

### Requirement: 四端全链路确定性同步与脚本幂等重放
治理结果 MUST 以金库 `scratch/baseline-rebuild/golden-new.db` 为单一事实源，一次性确定性导出并同步更新全部四个目标：① 仓库 SQL Server 基准脚本 `data/scripts/data-standards/ws/sqlserver/{10-main,20-derived}.sql`；② 仓库 SQLite 基准脚本 `data/scripts/data-standards/ws/sqlite/{10-main,20-derived}.sql`；③ 仓库预置数据库 `data/metadata-registry.db`；④ 本机活库 `C:\Users\matri\.metadata-registry\data\metadata-registry.db`（同步前必须创建时间戳备份，且严格保留活库运行期治理配置与账号数据）。双方言脚本 MUST 覆盖全部新增非空标准表、按 FK 拓扑序输出且支持空库顺序幂等重放。

#### Scenario: 空库顺序重放双方言脚本幂等无错
- **WHEN** 在全新空 SQLite 结构库上连续两轮顺序执行 `00-common.sql` → `10-main.sql` → `20-derived.sql` → `30-governance.sql`，并对 SQL Server 脚本执行全限定 schema 与 FK 拓扑校验
- **THEN** 两轮执行均零报错且两轮执行后的各表行数与内容哈希逐字节一致，SQL Server 脚本全部表引用均全限定 `mdr.*`/`ext.*` 且满足父先子后拓扑序

#### Scenario: 本机活库同步保留运行期治理配置并通过后端实测
- **WHEN** 备份并原子同步本机活库后重启后端服务，调用关联覆盖率、多跳一致性查询、值域/概念域/数据元概念检索等 REST API 与 MCP 只读工具
- **THEN** 活库原有账号、注册规范、默认注册机构、CTX 命名空间与审批流转规则 100% 无损保留，全部查询接口与 MCP 工具返回 200 且数据与治理目标一致

### Requirement: 上游标准值域与布尔值域枚举化及引用枚举子类型规范
全部存在上级代码表标准的衍生值域（`VD.STD.*`）与布尔值域（`VD.COM.BOOL.001`）MUST 依据 ISO/IEC 11179-31:2023 §7.4.2.11 / §7.4.2.13 / §7.4.5.2.1 与 WS/T 363.1-2023 §2 实施严格的子类型分级与允许值补全，不得将枚举代码表滞留为描述型值域：
- 16 个中小型现行国标/行标代码表值域（`VD.STD.GBT2261.1`、`GBT2261.2`、`GBT2261.4`、`GB3304`、`GBT4761`、`GBT4658`、`GBT12404`、`GBT12402`、`GBT6864`、`GBT18201`、`OCCDIS`、`OCCDIS.PNEU`、`GBT2659`、`GBT8561.L2`、`GBT8561.L3`、`WS218`）与 `VD.COM.BOOL.001` MUST 建模为 `LocalEnumeratedValueDomain` 并关联 `LocalEnumeratedConceptualDomain`，按国家现行有效标准（注日期引用按该版）完整写入 `PermissibleValue`、`PermissibleValueSet`、`ValueMeaning`、`ValueMeaningSet` 与 `PermissibleValueMeaning`；
- 15 个超大型/动态修订/面分类组合外部标准值域（`VD.STD.GBT6565`、`GBT4754`、`GBT16835`、`GBT2260`、`GBT14396` 及其 `.EXT`/`.NEO`/`.R` 子集、`GBT15657.B`/`.Z`、`ICDO3`、`TCHIA001`、`LOINC`、`GBT12403`、`WSDEPT`）MUST 建模为 `ReferenceEnumeratedValueDomain`（填报非空 `permitted_values_fieldname`）并关联 `ReferenceEnumeratedConceptualDomain`；
- 仅 2 个非枚举编制规则/组合语法标准值域（`VD.STD.GB11714`、`VD.STD.TNM`）保留为 `DescribedValueDomain`；
- 与上述枚举/引用枚举概念域对应的 `S1` 名称描述型值域 MUST 各自关联配对 `DescribedConceptualDomain`，且共享 `DEC` 同时关联对应枚举概念域与描述型概念域；
- 所有上游标准现行版本号、与 WS/T 363-2023 原文格式差异及参考旧表错字纠偏 MUST 登记至 `docs/data-governance/ws-2023-errata-archive.md`（`ERRATA-WS2023-008`）并在库内留痕。

#### Scenario: 生理性别、民族与布尔等本地枚举值域完整具备上游标准允许值
- **WHEN** 治理完成后查询 `VD.STD.GBT2261.1`、`VD.STD.GB3304`、`VD.STD.GBT2261.2`、`VD.STD.GBT4658`、`VD.STD.GBT2659`、`VD.STD.WS218` 与 `VD.COM.BOOL.001`
- **THEN** 上述值域全部为 `LocalEnumeratedValueDomain`、其概念域全部为 `LocalEnumeratedConceptualDomain`，具备非空且与现行标准一致的 `PermissibleValue` 与 `ValueMeaningSet`（例如 `VD.STD.GBT2261.1` 精确含 `0/1/2/9` 4 项、`VD.STD.GB3304` 精确含 `01`–`56` 56 项、`VD.COM.BOOL.001` 精确含 `T`/`F` 2 项）

#### Scenario: 超大型与动态外部标准规范建模为引用枚举型且跨子类型配对零冲突
- **WHEN** 治理完成后校验全部 `ReferenceEnumeratedValueDomain` 及其关联的 `ReferenceEnumeratedConceptualDomain` 和 8 个配对 `S1` 名称值域
- **THEN** 15 个超大型/动态外部标准值域全部位于 `reference_enumerated_value_domain` 且具非空 `permitted_values_fieldname`，其概念域全部位于 `reference_enumerated_conceptual_domain`，§7.4.5.2.1 子类型匹配 100% 合规，且关联分析 `CD_MISMATCH` 仍恒为 0
