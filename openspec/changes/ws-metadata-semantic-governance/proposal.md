## Why

当前系统从 WS/T 363-2023 与 WS/T 364-2023 导入的卫生健康信息基准数据之外，额外衍生的 1,856 条值域（`VD*`）与 2,157 条概念域（`CD*`）采用 1:1 机械镜像方式生成，存在严重的语义重复、复用率为零、命名叠加「代码值域」与对象类场景前缀、100% 概念域被表示层术语污染、定义与计量维度全空、297 条 WS 364 `CV*` 误标 `S2` 数据类型，以及活库中 94 条姓名族数据元概念（`DEC`）结构残缺且覆盖率仅 4.2% 等问题。为严格契合 ISO/IEC 11179-1/3/31/5 的概念与表示正交解耦原则并保证基准脚本、预置库与活库的一致性，需要对全部额外衍生元数据开展系统性语义治理。

## What Changes

- **严格守护标准本体并建立永久勘误档案**：2,212 条 WS/T 363-2023 数据元（`DE*`）本体与 300 条 WS/T 364-2023 值域（`CV*`）本体 100% 忠实标准原文不动；修正 297 条 `CV*` 导入附加元属性 `data_type_id`（`S2 → S3`）；建立永久标准勘误档案 `docs/data-governance/ws-2023-errata-archive.md` 并在受管项 `explanatory_comment` 双向留痕，记录全部原文错漏与更正依据。
- **值域层全量语义归并（方案 A）与规范命名**：按语义领域 × 规范计量单位 × 表示格式归并全部 1,856 条衍生 `VD*`（区分外部国标全集与子集、拆开 `GB/T 15657` 中医病名与证候、合并完全重复 `S2` 枚举、码值倒置组严禁合并值域但共享概念域、合并 `L`/`D`/`DT`/`T`/`S1`/`N` 冗余值域）；彻底清除「值域」后缀与对象类场景前缀；补全值域定义、规范计量单位与修正 8 处 OCR 格式错字。
- **概念域层去污染、跨表示聚合与计量三元闭环**：彻底清除全部 2,157 条概念域中的「值域」「代码」「代码表」「（单位）」等表示层术语；实现代码/名称、日期/日期时间、码值倒置、同量纲多单位及同义 `CV*` 对的跨表示概念域共享；清理孤儿概念域 `CD-VD04.01.034.00`；补全全部枚举概念域的 `value_meaning_set`；建立完整的 `MeasureClass` ↔ `Dimensionality` ↔ `UnitOfMeasure` 三元闭环（满足 §7.4.5.3 非空交集不变式）。
- **全库数据元概念（DEC）、对象类（OC）与特性（Property）同步治理**：清理活库 94 条未闭环姓名族实验数据（含 3 个孤立对象类）；为全部 2,212 条数据元建设规范克制的 `ObjectClass`、`Property` 与 `DataElementConcept` 体系，实现跨表示共享 DEC，使全部带值域数据元在多跳概念域一致性核查中 100% 达到 `CONSISTENT`。
- **启用独立语义化标识符规范（BREAKING — 衍生条目标识符变更）**：弃用借用单条 DE 4 段码的 `VD<aa.bb.ccc.dd>` / `CD-VD<aa.bb.ccc.dd>`，在 `ws-` 命名空间下为共享衍生值域、概念域、计量类/维度/计量单位、对象类/特性/数据元概念启用独立语义化标识符与确定性 UUIDv5，并确保 100% 正交受管链闭环。
- **四端全链路同步与导出管线扩展**：通过声明式语义目录与确定性治理管线重建金库 `golden-new.db`，扩展 `gen_scripts_sqlserver.py` 导出新增非空标准表至 SQL Server 与 SQLite 双方言 `10-main.sql`/`20-derived.sql`，刷新预置库 `data/metadata-registry.db`，并在备份保护下原子同步本机活库。
- **上游标准值域与布尔值域枚举化治理（Phase 2 增补）**：按 ISO/IEC 11179-31:2023 将 16 个中小型现行国标/行标值域与 `VD.COM.BOOL.001`（布尔标志）由描述型升级为 `LocalEnumeratedValueDomain` ↔ `LocalEnumeratedConceptualDomain` 并补全完整权威允许值与值含义；将 15 个超大型/动态/面分类组合外部标准值域升级为 `ReferenceEnumeratedValueDomain` ↔ `ReferenceEnumeratedConceptualDomain`（含 `permitted_values_fieldname`）；仅 2 个规则型标准（`GB 11714`、`TNM`）保留描述型；同步拆分 8 个配对 `S1` 名称值域的描述型概念域并扩展导出/同步/门禁管线对引用枚举表的支持，同时在勘误档案补充 `ERRATA-WS2023-008`。

## Capabilities

### New Capabilities
- `ws-metadata-semantic-governance`: 定义 WS/T 363-2023 与 WS/T 364-2023 卫生信息基准数据之外全部衍生元数据（值域、概念域、计量类/维度/计量单位、对象类/特性/数据元概念、标准勘误档案及四端同步产物）的 ISO/IEC 11179 语义归并、命名规范、标识体系、正交闭环与验收契约。

### Modified Capabilities
<!-- 无既有能力规范契约变更；既有 association-analytics、dimensionality-management、administered-item-closure 等能力保持原契约并在本治理中作为验收准绳。 -->

## Impact

- **声明式语义目录与治理管线**：新增 `scratch/ws-semantic-governance/`（语义目录 JSON、治理变换脚本、全量不变式核验器与活库同步器）；扩展 `scratch/baseline-rebuild/gen_scripts_sqlserver.py` 与金库 `scratch/baseline-rebuild/golden-new.db`。
- **仓库基准脚本与预置库**：更新 `data/scripts/data-standards/ws/sqlserver/{10-main,20-derived}.sql`、`data/scripts/data-standards/ws/sqlite/{10-main,20-derived}.sql`、`data/metadata-registry.db`，以及 `data/README.md`、`data/scripts/data-standards/ws/README.md`。
- **勘误档案文档**：新增 `docs/data-governance/ws-2023-errata-archive.md`。
- **本机活库**：先做时间戳 `.bak` 备份后原子同步 `C:\Users\matri\.metadata-registry\data\metadata-registry.db`（保留治理配置与账号数据）。
- **应用代码**：不改动数据库表结构与 `mdr`/`ext` schema；视验证需要可补充只读治理符合性测试。
