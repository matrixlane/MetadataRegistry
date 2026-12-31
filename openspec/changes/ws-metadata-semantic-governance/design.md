## Context

参见 `proposal.md` 与已确认的 Superpowers 设计文档 [2026-12-27-ws-metadata-semantic-governance-design.md](../../../docs/superpowers/specs/2026-12-27-ws-metadata-semantic-governance-design.md)。

当前基准管线现状：
- 金库 `scratch/baseline-rebuild/golden-new.db`（112 表，UUID=16 字节 BLOB，时间戳=epoch 毫秒 INTEGER）承载全部 WS/T 363-2023（2,212 DE）与 WS/T 364-2023（300 CV）及其 1:1 机械镜像生成的 1,856 `VD*`、2,157 `CD*`（含 1 条孤儿 `CD-VD04.01.034.00`）；金库中 `object_class`/`property`/`data_element_concept`/`data_element_concept_domain`/`measure_class`/`dimensionality`/`unit_of_measure`/`value_meaning_set` 均为 0 行。
- 导出器 `scratch/baseline-rebuild/gen_scripts_sqlserver.py` 自金库一次性导出 `data/scripts/data-standards/ws/{sqlserver,sqlite}/{10-main,20-derived}.sql`，并校验全表拆分计数与外键拓扑顺序。
- 预置库 `data/metadata-registry.db` 由金库拷贝生成；本机活库 `C:\Users\matri\.metadata-registry\data\metadata-registry.db` 在基准数据基础上还包含运行期治理配置（账号、个人版默认 RA/Registrar、CTX 命名空间、审批流转规则）以及 94 条未闭环的 `CANDIDATE` 姓名族 DEC 实验数据（49 OC + 1 Property）。
- 应用端已具备完整校验契约：`AdministeredItemClosureConformanceTest`（§9.4.1.2 正交受管链闭环）、`ValueDomainAssociationValidator`（§7.4.5.3 UoM ↔ Dimensionality 计量类交集非空）、`AssociationAnalyticsService`（四类标准关联覆盖率与 `DE→VD→CD` / `DE→DEC→CD` 多跳一致性核查）。

## Goals / Non-Goals

**Goals:**
- 建立**声明式语义目录 + 确定性治理变换管线**，作为 WS 衍生元数据治理的唯一事实源与可重复构建入口。
- 100% 保持 2,212 条 WS 363 数据元本体与 300 条 WS 364 `CV*` 本体忠实标准原文；任何标准原文错漏或更正均记录至永久勘误档案 `docs/data-governance/ws-2023-errata-archive.md` 并在受管项 `explanatory_comment` 双向留痕。
- 按方案 A 完成 1,856 条衍生值域全量语义+单位+格式归并、2,157 条概念域去污染与跨表示聚合、完整计量三元闭环（`MeasureClass`/`Dimensionality`/`UnitOfMeasure`）、全部 `LocalEnumeratedConceptualDomain` 的 `value_meaning_set` 补齐，以及全库 2,212 条 DE 的 `ObjectClass`/`Property`/`DataElementConcept` 同步建模。
- 为全部新增/归并衍生实体启用独立语义化标识符与确定性 UUIDv5，保证 `ws-` 命名空间全局唯一与正交受管链 100% 闭环。
- 扩展 `gen_scripts_sqlserver.py` 导出全部新增非空表至 SQL Server 与 SQLite 双方言 `10-main.sql`/`20-derived.sql`，同步刷新 `data/metadata-registry.db` 并安全原子同步本机活库。

**Non-Goals:**
- 不变更任何数据库表结构（`mdr`/`ext` schema、Flyway 迁移、JPA 实体类均不改动）。
- 不改动 `00-common.sql`（G20 语言基准）与 `30-governance.sql`（注册治理基准）的语义与数据。
- 不修改 WS/T 363-2023 数据元本体（名称/定义/标识符/配对）与 WS/T 364-2023 值域代码本体（名称/编码/值含义）；原文错字不直接覆盖标准本体，仅登记勘误并在衍生层防污染。
- 不在本变更中新增达梦（DM8）方言 WS 脚本（沿用现有仓库状态，仅同步 SQL Server 与 SQLite 双方言）。
- 不引入 ISO/IEC 11179-31 `Value_Domain_Subset` 新表（当前 schema 无此表；子集关系通过独立子集值域 + 共享概念域 + `explanatory_comment`/定义说明表达）。

## Decisions

### 决策 1：声明式语义目录驱动 + 确定性治理管线（vs. 线上直改脚本 / API 逐条调用）
- **选择**：在 `scratch/ws-semantic-governance/` 构建声明式语义目录（外部标准值域、内联枚举值域、计量类/维度/计量单位、描述型值域、概念域、全库 OC/Property/DEC 映射、勘误清单）与确定性治理脚本 `govern_ws_semantics.py`，作用于当前金库基线副本 → 产出治理后 `golden-new.db` → 驱动下游脚本、预置库与活库同步。
- **理由**：语义分类与归并（如区分 `GB/T 15657` 病名 vs 证候、识别 4 组码值倒置、区分 372 条数值量纲与单位、切分 2,212 条 DE 的对象类与特性）需要高度可读、可逐项审阅的中间产物；单一金库驱动四端同步能确保 SQL Server 脚本、SQLite 脚本、预置库与活库零漂移，且两次运行产物确定性一致。
- **备选排除**：原地修补活库难以同步重构基准脚本；通过 REST/MCP 接口逐条调用跨数千事务无原子性且无法产出 `data/scripts/`。

### 决策 2：受保护标准本体的 UUID 与标识符原样延续，衍生实体采用确定性 UUIDv5 与独立语义化标识符
- **选择**：
  - 2,212 条 `DE*` 与 300 条 `CV*`（及其 4,157+ 允许值与值含义、34 条参考文档、2,212 条配对、`ws-` 命名空间与 WJW 机构）**保留既有 UUID 与标识符**；
  - 全部治理后共享衍生实体采用 `uuid5(MINT_NS_GOV, "<entity_type>:<identifier>")` 确定性生成 UUID，标识符归属 `ws-` 命名空间，按类型分层前缀：`VD.STD.*`、`VD.ENUM.*`、`VD.COM.{BOOL,DATE,DT,TIME,STR,NUM}.*`、`CD.CV.*`、`CD.STD.*`、`CD.ENUM.*`、`CD.COM.*`、`CD.SH.*`、`MC.*`、`DIM.*`、`UOM.*`、`OC.*`、`PROP.*`、`DEC.<PART>.*`；
  - 全部衍生实体的 `administered_item.origin` 标记为 `'WS/T 363-2023/WS/T 364-2023 语义治理衍生'`，注册状态统一 `STANDARD`（`effective_date = 2024-04-01`），与标准原样导入条目在溯源上清晰区分。
- **理由**：彻底解除衍生值域/概念域与单条 DE 4 段码的错误绑定，同时保证重跑幂等、外部引用既有 DE/CV UUID 不断链。

### 决策 3：计量体系与 Concept 基类严格满足 JPA 继承与 §7.4.5.3 校验契约
- **选择**：
  - 依据 `StandardInheritanceConformanceTest` 实测继承链，`ConceptualDomain`、`DataElementConcept`、`ObjectClass`、`Property`、`ValueMeaning`、`MeasureClass`、`Dimensionality`、`UnitOfMeasure` 均继承自 `Concept → Item`，写入金库时必须成对补齐 `item` 与 `concept` 基行；
  - 所有带计量单位的数值值域必须关联 `unit_of_measure_id`（`UnitOfMeasure` 关联 ≥1 `MeasureClass`），其对应定量概念域必须关联 `dimensionality_id`（`Dimensionality` 关联对应 `MeasureClass`），强制满足 `ValueDomainAssociationValidator` 的非空交集断言；
  - 所有 `LocalEnumeratedConceptualDomain` 均补建 `value_meaning_set`（`item` 基行 + `start_date_time` epoch 毫秒），使枚举概念域与 `ValueMeaning` 完整关联。

### 决策 4：全库对象类克制化建模与跨表示共享 DEC
- **选择**：彻底清理活库中 94 条未闭环的 `CANDIDATE` 姓名族实验数据（含 5 条空链接与 3 个孤立 OC）；按 WS/T 363-2023 16 个专业分册构建约 40–60 个核心领域 `ObjectClass` 与约 100–160 个无表示词 `Property`，业务角色/动作限定词体现在 DEC 名称限定词而非对象类爆炸；确保 49 对「代码 + 名称」DE、12 对「日期 + 日期时间」DE 及同语义不同单位指标共享同一 DEC，且每条 DEC 经 `data_element_concept_domain` 关联至其下全部 DE 所达概念域集合，实现多跳核查 100% `CONSISTENT`。

### 决策 5：导出管线扩展与活库安全原子同步
- **选择**：
  - 扩展 `scratch/baseline-rebuild/gen_scripts_sqlserver.py`，将新增非空内容表（`measure_class`、`dimensionality`、`dimensionality_measure_class`、`unit_of_measure`、`unit_of_measure_class`、`object_class`、`property`、`data_element_concept`、`data_element_concept_domain`、`value_meaning_set`、`reference_enumerated_conceptual_domain`、`reference_enumerated_value_domain`）按 FK 拓扑序编入 `10-main.sql`，其受管链/来源/提交记录编入 `20-derived.sql`，双方言（SQL Server / SQLite）同步产出并通过全表行数拆分断言与空库双轮幂等重放；
  - 活库同步采用“停止服务 → 完整 `.bak` 备份 → 单事务按白名单保留活库专属治理/账号/流转规则/历史版本表，替换 WS 基准及衍生数据层 → 跑全量 10 项不变式核验 → 启动服务并跑 REST/MCP 实测”的安全方案。

### 决策 6：上游标准值域三层分级与布尔值域本地枚举化（Phase 2 增补）
- **选择**：遵循 **ISO/IEC 11179-31:2023** §7.4.2.11 / §7.4.2.13 / §7.4.5.2.1 与 **WS/T 363.1-2023** §2（不注日期引用适用现行最新版、注日期引用适用该版）：
  - **16 个中小型现行国标/行标 `VD.STD.*` + `VD.COM.BOOL.001`**（共 17 个）转为 `LocalEnumeratedValueDomain` ↔ `LocalEnumeratedConceptualDomain`，以独立声明式码表文件 `catalog_std_pvs.json` 承载全部经权威核验的允许值（`PermissibleValue`）、值含义（`ValueMeaning`）、`PermissibleValueSet`、`PermissibleValueMeaning` 与 `ValueMeaningSet`；其中 `VD.STD.GBT8561.L2` 与 `VD.STD.GBT8561.L3` 共用 `CD.STD.GBT8561` 并复用专业系列 `ValueMeaning`；
  - **15 个超大型/动态/面分类组合外部标准 `VD.STD.*`**（`GBT6565`/`GBT4754`/`GBT16835`/`GBT2260`/`GBT14396` 及其 3 个子集/`GBT15657.B`/`.Z`/`ICDO3`/`TCHIA001`/`LOINC`/`GBT12403`/`WSDEPT`）转为 `ReferenceEnumeratedValueDomain`（规范填写 `permitted_values_fieldname`）↔ `ReferenceEnumeratedConceptualDomain`；
  - **2 个非枚举编制规则/组合语法 `VD.STD.*`**（`GB11714`、`TNM`）保留 `DescribedValueDomain` ↔ `DescribedConceptualDomain`；
  - 原与上述 `CD.STD.*` 共享概念域的 **8 个 `S1` 名称值域**（`VD.COM.STR.008`–`015`）改绑各自配对 `DescribedConceptualDomain`，并由对应共享 `DEC` 同时关联 `RECD` 与 `DCD`，严守 §7.4.5.2.1 子类型一致与多跳零不一致。
- **理由**：彻底解决 `VD.STD.GBT2261.1` 等存在明确上级代码表却停留在描述型、无允许值的问题，同时严格杜绝臆造未核验码值与把数万条动态外部术语塞入基准 SQL 的失真风险。

## Risks / Trade-offs

- **[Risk] 2,212 条 DE 的语义归并目录若存在个别误归并（如把不同语义轴的偶同码表或子集合并）** → **Mitigation**：所有外部标准（101 条）、枚举（187 条）、计量单位（60 种）、对象类与特性均显式落盘为目录并附逐项语义审阅脚本，对已知高风险案例（`GB/T 15657` 病名/证候、`GB/T 14396` R 编码与专项子集、职业病目录 vs 尘肺、ICD-O-3 vs TNM、4 组码值倒置、`贫血分级` vs `摄盐量分级`、`浮肿状况` vs `阴道分泌物清洁度`）编写专项回归断言。
- **[Risk] SQLite 64 表 JOIN 上限导致部分应用查询在复杂实体增多后触发限制** → **Mitigation**：数据不增新表，仅填充既有标准表；同步后通过真实启动的后端服务实测 `GET /api/v1/associations/coverage`、`GET /api/v1/associations/query`（含 `CD_MISMATCH`）、各实体列表与详情接口及 MCP 工具验证零 500 错误。
- **[Risk] 活库同步误删个人版运行期治理配置（账号、默认 RA/Registrar、CTX 命名空间、注册规范）** → **Mitigation**：同步前强制备份带时间戳 `.bak`；同步脚本在事务提交前断言保留表（`account`、`registry_specification`、`registrar`、`registration_transition_rule`、`namespace(CTX)`、`flyway_schema_history` 等）行数与主键 100% 不变，异常即全量回滚。
- **[Risk] 既有脚本导出器 `gen_scripts_sqlserver.py` 依赖旧的硬编码计数声明与表拆分清单** → **Mitigation**：更新 `gen_scripts_sqlserver.py` 的表清单、FK 拓扑检查与计数断言，在全新空 SQLite 容器执行 `00 → 10 → 20 → 30` 两遍并做全表逐行校验，同时校验 SQL Server 脚本语法与全限定 `mdr.*`/`ext.*` 表名。

## Migration Plan

1. 备份当前 `scratch/baseline-rebuild/golden-new.db`、`data/metadata-registry.db` 与 `C:\Users\matri\.metadata-registry\data\metadata-registry.db`。
2. 构建并校验全部声明式语义目录与 `docs/data-governance/ws-2023-errata-archive.md`。
3. 运行 `govern_ws_semantics.py` 产出治理后 `golden-new.db`，运行全量 10 项不变式门禁。
4. 扩展并运行 `gen_scripts_sqlserver.py` 重生成 SQL Server 与 SQLite `10-main.sql`/`20-derived.sql`，在空 SQLite 容器验证两轮幂等重放。
5. 拷贝更新 `data/metadata-registry.db`，同步更新 `data/README.md` 与 `data/scripts/data-standards/ws/README.md`。
6. 停止本地后端服务，原子同步本机活库并核验保留表与 10 项不变式，重启后端并运行 Java 守护测试与真实 API/MCP 验收。
7. **回滚方案**：若任一验证失败，直接用步骤 1 的 `.bak` 还原活库与预置库/金库，`git checkout` 还原脚本与文档，零残留恢复。
