## 1. 基线备份与标准勘误档案建设

- [x] 1.1 对当前金库 `scratch/baseline-rebuild/golden-new.db`、预置库 `data/metadata-registry.db` 与本机活库 `C:\Users\matri\.metadata-registry\data\metadata-registry.db` 创建带时间戳的 `.bak` 完整备份，并核验备份文件存在且与源库 SHA-256 逐字节一致
- [x] 1.2 编制结构化勘误清单 `scratch/ws-semantic-governance/errata_archive.json` 并生成永久档案 `docs/data-governance/ws-2023-errata-archive.md`（覆盖 `ERRATA-WS2023-001`–`007`：297 条 `CV*` 误标 `S2→S3` 及 `CV03.00.202`/`VD03.00.138.00`、8 处 OCR 格式错字、计量单位字符分裂与 `ptmol/L`、`I 期`/`Ⅰ期` 字符变体、3 条缺失 CV 引用、WS 363 原文笔误、2026-10 同码两义历史裁决），核验每条勘误均含标准出处、原文摘录、更正决定与必须更正的理由

## 2. 声明式语义治理目录构建（值域、概念域与计量体系）

- [x] 2.1 构建外部标准值域语义目录 `catalog_standards_vd.json`（覆盖全部 101 条 `S3` 描述型与误落 `S1` 的 GB 11714/LOINC），校验 `GB/T 15657` 拆分为中医病名/中医证候、`GB/T 14396` 区分全集与 R 编码子集、职业病目录区分全集与尘肺子集、`ICD-O-3` 与 `TNM 分期` 独立，无误合并且无残留「值域」后缀
- [x] 2.2 构建内联枚举值域语义目录 `catalog_enum_vd.json`（覆盖全部 187 条枚举型 `VD*`），校验 19 组 63 条完全重复与 `I 期`/`Ⅰ期` 变体全部归并、4 组码值倒置严禁合并值域但绑定共享概念域、跨语境偶同码表（如贫血分级 vs 摄盐量分级）概念域不混淆
- [x] 2.3 构建计量三元目录 `catalog_uom_dim.json`（`MeasureClass`、`Dimensionality`、`UnitOfMeasure` 及对应关联与字符编码清洗映射），校验所有单位符号统一为法定符号（无 `ptmol/L`、`µ`/`μ` 分裂、全角 `％`），每个 UoM 至少关联 1 个 `MeasureClass`，且全部维度-计量类-单位满足 §7.4.5.3 非空交集不变式
- [x] 2.4 按方案 A 构建描述型值域语义目录 `catalog_described_vd.json`（覆盖 `L` 293→1、`D8` 96→1、`DT15` 55→1、`T6` 1、`S1` 751 条按结构化语义域与文本长度归并、`N` 372 条按语义量纲×单位×格式归并），校验全部 1,856 条原衍生 `VD*` 均有唯一归属且 8 处 OCR 格式错字均已修正并关联勘误编号
- [x] 2.5 构建全量概念域语义目录 `catalog_cd.json`（覆盖 300 条 `CV*` 对应概念域与全部归并衍生值域对应概念域），校验 100% 无「值域/代码/代码表/编码/标志/（单位）」污染词、100% 具非空中文定义、跨表示聚合到位（49 对代码/名称、12 对日期/日期时间、4 组码值倒置、同量纲多单位、`CV05.01.001`/`CV05.10.037` 与 `CV09.00.217`/`CV09.00.218`）、孤儿 `CD-VD04.01.034.00` 已剔除

## 3. 全库对象类、特性与数据元概念语义目录构建

- [x] 3.1 按 WS/T 363-2023 16 个主题分册与 ISO/IEC 11179-31/5 构建克制规范的对象类目录、特性目录与全库 2,212 条 DE 的数据元概念目录 `catalog_oc_prop_dec.json`，核验无动作角色爆炸、特性不含表示词、全部 2,212 条 DE 100% 映射有效 DEC
- [x] 3.2 核验 `catalog_oc_prop_dec.json` 的跨表示共享与多跳一致性：确认 49 对代码/名称与 12 对日期/日期时间 DE 共享同一 DEC、所有 DEC 完整绑定 `object_class_id`/`property_id`/`conceptual_domain_ids`，且全部 2,209 条带值域 DE 满足 `DE→VD→CD` ∈ `DE→DEC→CD` 100% 一致，0 孤立 OC、0 孤立 Property

## 4. 确定性治理变换管线与金库重建

- [x] 4.1 编写确定性治理变换脚本 `scratch/ws-semantic-governance/govern_ws_semantics.py`，以备份前的金库基线与第 2–3 节语义目录为输入重建 `scratch/baseline-rebuild/golden-new.db`（保留 2,212 DE 与 300 CV 原 UUID 与本体文案；更新 297 `CV*` `data_type_id` 为 `S3` 并写勘误注释；以独立语义化标识符与确定性 UUIDv5 写入治理后 VD/CD/PV/VM/VMS/MC/DIM/UOM/OC/PROP/DEC 及其完整 `item`/`concept`/正交受管链/epoch 毫秒时间戳），并执行两次连续重跑确认产物确定性一致
- [x] 4.2 编写独立全量不变式核验脚本 `scratch/ws-semantic-governance/verify_governance.py` 并在治理后 `golden-new.db` 上运行，确认全部 10 项硬闸口（WS 363/364 本体逐字零漂移、勘误双向留痕、VD 命名/定义/去重/格式、CD 去污染/定义/无孤儿/VMS 完备、§7.4.5.3 计量三元非空交集、全库 DEC 覆盖与多跳 100% `CONSISTENT`、§9.4.1.2 受管链闭环 0 违例、全表 FK 子集 0 违例、时间戳 0 TEXT、独立标识符零借用 DE 4 段码）全部 PASS

## 5. 双方言基准脚本导出、预置库刷新与文档同步

- [x] 5.1 扩展 `scratch/baseline-rebuild/gen_scripts_sqlserver.py`，支持按 FK 拓扑序导出新增非空标准表（`measure_class`、`dimensionality`、`dimensionality_measure_class`、`unit_of_measure`、`unit_of_measure_class`、`object_class`、`property`、`data_element_concept`、`data_element_concept_domain`、`value_meaning_set`）及其受管链与标识链，重新生成 `data/scripts/data-standards/ws/sqlserver/{10-main,20-derived}.sql` 与 `data/scripts/data-standards/ws/sqlite/{10-main,20-derived}.sql`
- [x] 5.2 在全新空 SQLite 结构容器上连续两轮顺序重放 `00-common.sql` → `10-main.sql` → `20-derived.sql` → `30-governance.sql`，验证零报错且两轮表行数与内容哈希逐字节一致；同时对 SQL Server 脚本执行全限定 `mdr.*`/`ext.*` 表名与 FK 拓扑序静态检查通过
- [x] 5.3 用验证通过的 `golden-new.db` 刷新预置库 `data/metadata-registry.db`，并同步更新 `data/README.md` 与 `data/scripts/data-standards/ws/README.md`（记载新基准表清单、独立标识符规范与勘误档案入口）

## 6. 本机活库安全原子同步与端到端实机验证

- [x] 6.1 编写活库原子同步脚本 `scratch/ws-semantic-governance/sync_live_db.py`，停止本地后端服务，对 `C:\Users\matri\.metadata-registry\data\metadata-registry.db` 进行原子同步（清理旧 94 条实验姓名族 DEC/49 OC/1 Property 与 1:1 冗余 VD/CD，灌入治理终态，同时严格保留活库运行期治理表与账号数据），并在活库上运行 `verify_governance.py` 及保留表无损断言全绿
- [x] 6.2 运行后端守护与集成测试（`StandardInheritanceConformanceTest`、`AdministeredItemClosureConformanceTest`、`AssociationAnalyticsSqliteIntegrationTest` 等），确认全部通过且零新增回归
- [x] 6.3 重启本地后端服务，通过 REST API 与 MCP 只读工具（`get-association-coverage`、`query-association-links` 含 `CD_MISMATCH`、`search-metadata`、`get-item-detail`）在活库上抽查验证性别/民族/疾病诊断/费用/姓名/布尔/日期等典型案例与全库覆盖率/一致性指标全部达标

## 7. 增补阶段：上游标准值域与布尔值域枚举化治理

- [x] 7.1 核验 16 个中小型现行国标/行标代码表与 `VD.COM.BOOL.001` 的权威允许值及 15 个超大型/动态外部标准的引用枚举口径，更新 `scratch/ws-semantic-governance/errata_archive.json` 新增 `ERRATA-WS2023-008` 并重新渲染 `docs/data-governance/ws-2023-errata-archive.md`
- [x] 7.2 编制声明式上游标准允许值目录 `scratch/ws-semantic-governance/catalog_std_pvs.json`，更新 `build_catalogs.py` 与 `test_catalogs.py` 支持三层值域分级（`LOCAL_ENUM`/`REF_ENUM`/`DESC`）、`VD.COM.BOOL.001` 本地枚举化、`VD.STD.GBT8561.L2`/`L3` 共享值含义以及 8 个配对 `S1` 名称值域的描述型概念域拆分，确保全部契约测试全绿
- [x] 7.3 扩展 `govern_ws_semantics.py` 写入 `LocalEnumeratedValueDomain` 新增标准允许值/值含义/值含义集与 `ReferenceEnumeratedValueDomain`/`ReferenceEnumeratedConceptualDomain` 记录，重建 `scratch/baseline-rebuild/golden-new.db` 并验证双跑确定性一致
- [x] 7.4 扩展 `verify_governance.py` 增加三层子类型完备性、§7.4.5.2.1 三子类型一一对应、标准码表条数与核心码值断言、`permitted_values_fieldname` 非空断言，并在 `golden-new.db` 上全绿通过
- [x] 7.5 扩展 `scratch/baseline-rebuild/gen_scripts_sqlserver.py` 与 `sync_live_db.py` 纳入 `reference_enumerated_conceptual_domain` 与 `reference_enumerated_value_domain` 两表，重新导出 SQL Server 与 SQLite 双方言 `10-main.sql`/`20-derived.sql`，通过空库两轮 SQLite 重放与 SQL Server 静态/FK 校验，刷新预置库 `data/metadata-registry.db` 并同步文档
- [x] 7.6 原子同步本机活库 `C:\Users\matri\.metadata-registry\data\metadata-registry.db`（保留 21 张本地运营/治理表），重跑 10 项门禁、Java 守护与集成测试、更新并重跑 Playwright API 冒烟测试（新增标准本地枚举与引用枚举断言）及实机 MCP 协议验证，全部通过后完成评审与状态更新
