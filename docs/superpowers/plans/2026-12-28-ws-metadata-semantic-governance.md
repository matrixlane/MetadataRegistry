# WS/T 363/364-2023 衍生元数据全量语义治理 — 实施计划

日期：2026-12-28  
关联设计：[2026-12-27-ws-metadata-semantic-governance-design.md](../specs/2026-12-27-ws-metadata-semantic-governance-design.md)  
关联 OpenSpec：`openspec/changes/ws-metadata-semantic-governance/`

---

## 阶段一：备份与勘误档案（Tasks 1.1–1.2）

1. **三库 SHA-256 备份**（`scratch/ws-semantic-governance/backup_dbs.py`）：
   - 备份 `scratch/baseline-rebuild/golden-new.db`、`data/metadata-registry.db`、`C:\Users\matri\.metadata-registry\data\metadata-registry.db` 为 `*.bak-pre-semgov-20261228`；
   - 核验各备份文件与源库 SHA-256 一致；保存基线摘要 JSON（`pre_gov_baseline.json`）供事后逐条对比。
2. **勘误清单与永久档案**：
   - 编写 `scratch/ws-semantic-governance/errata_archive.json`（覆盖 `ERRATA-WS2023-001`–`007`）；
   - 编写并执行渲染器 `render_errata_archive.py` 生成 `docs/data-governance/ws-2023-errata-archive.md`。

## 阶段二：声明式语义目录构建与单元测试（Tasks 2.1–2.5 & 3.1–3.2）

采用 **TDD（先写目录契约与语义回归测试 `test_catalogs.py`，红→绿）**：
1. 先编写 `scratch/ws-semantic-governance/test_catalogs.py` 固化全部语义硬约束：
   - 100% 覆盖 2,212 条 DE、300 条 CV、1,856 条原衍生 VD；
   - 全部高危语义专项断言：`GB/T 15657` 拆 2 域（病名 12 DE / 证候 11 DE）、`GB/T 14396` 区分全集与 R 编码子集、职业病目录拆全集与尘肺子集、`ICD-O-3` 与 `TNM 分期` 独立、4 组码值倒置严禁合 VD 但必合 CD、`I 期`/`Ⅰ期` 归一、贫血分级 vs 摄盐量分级不混 CD、`CV05.01.001`/`CV05.10.037` 与 `CV09.00.217`/`CV09.00.218` 共享 CD、`CV04.10.005`/`CV04.50.010` 不误合 CD；
   - 0 个衍生 VD 以「值域」结尾或含 OCR 格式错字，0 个空定义；
   - 0 个 CD 含「值域/代码/代码表/编码/标志/（单位）」污染词，0 个空定义，0 个孤儿 CD；
   - §7.4.5.3 计量三元非空交集断言（`UoM.measure_classes ∩ CD.dimensionality.measure_classes != ∅`）；
   - 全库 2,212 条 DE 100% 关联有效 DEC，49 对代码/名称与 12 对日期/日期时间共享同一 DEC，0 孤立 OC/Property，2,209 条带值域 DE 100% `DE→VD→CD ∈ DE→DEC→CD`。
2. 编写目录构建器 `build_catalogs.py`（结合深度语义审阅表与精确规则）生成并审阅：
   - `catalog_uom_dim.json`（计量类 `MC.*`、维度 `DIM.*`、计量单位 `UOM.*` 及字符清洗表）
   - `catalog_standards_vd.json`（外部标准值域 `VD.STD.*`）
   - `catalog_enum_vd.json`（内联枚举值域 `VD.ENUM.*`）
   - `catalog_described_vd.json`（方案 A 描述型值域 `VD.COM.*`）
   - `catalog_cd.json`（全量概念域 `CD.CV.*`/`CD.STD.*`/`CD.ENUM.*`/`CD.COM.*`/`CD.SH.*`）
   - `catalog_oc_prop_dec.json`（全库对象类 `OC.*`、特性 `PROP.*`、数据元概念 `DEC.*` 与 2,212 DE 全量映射）
3. 跑通 `test_catalogs.py` 全绿并输出人工抽检摘要审阅高风险分组。

## 阶段三：确定性金库重建与 10 项硬闸口核验（Tasks 4.1–4.2）

1. 先编写独立核验脚本 `scratch/ws-semantic-governance/verify_governance.py`（实现全部 10 项硬闸口 + `AdministeredItemClosureConformanceTest` 等价 SQL + 80+ 组 FK 子集断言 + `Concept` 基行完备断言 + 时间戳 0 TEXT 断言），在治理前金库上运行确认红态失败。
2. 编写并运行 `scratch/ws-semantic-governance/govern_ws_semantics.py`：
   - 以备份金库为只读输入，重建 `scratch/baseline-rebuild/golden-new.db`；
   - 完整保留 2,212 DE 与 300 CV 原 UUID、原名称/定义/PV/VM/参考文档/配对；
   - 修正 297 `CV*` `data_type_id`（`S2→S3`）并写入勘误注释 `[ERRATA-WS2023-001]`；
   - 清除旧 1,856 `VD*` / 2,157 `CD*` 及旧衍生 PV/VM/受管链行，写入治理后全部 VD/CD/PV/VM/VMS/MC/DIM/UOM/OC/PROP/DEC 及完整正交受管链（`STANDARD`、`effective_date=2024-04-01`、`ws-` 命名空间、确定性 UUIDv5、epoch 毫秒时间戳）。
3. 连续两次运行 `govern_ws_semantics.py` 校验产物确定性一致，并运行 `verify_governance.py` 确认全部 10 项硬闸口全绿。

## 阶段四：双方言基准脚本导出、空库幂等重放与预置库刷新（Tasks 5.1–5.3）

1. 扩展 `scratch/baseline-rebuild/gen_scripts_sqlserver.py`：
   - 将新增非空表（`measure_class`、`dimensionality`、`dimensionality_measure_class`、`unit_of_measure`、`unit_of_measure_class`、`object_class`、`property`、`data_element_concept`、`data_element_concept_domain`、`value_meaning_set`）按 FK 拓扑序编入 `10-main.sql`，受管链/提交/来源编入 `20-derived.sql`；
   - 同步更新 `DECLARED_COUNTS` 与预期拆分断言，重生成 SQL Server 与 SQLite 双方言 `10-main.sql` / `20-derived.sql`。
2. 空库双轮幂等重放验证：基于 `scratch/baseline-rebuild/golden-container.db` 副本依次执行 `00-common` → `10-main` → `20-derived` → `30-governance` 两遍，断言零报错、两轮全表行数与内容哈希逐字节一致、且跑过 `verify_governance.py`；静态检查 SQL Server 脚本表名全限定（`mdr.*`/`ext.*`）与拓扑序无误。
3. 拷贝更新 `data/metadata-registry.db`，并更新 `data/README.md` 与 `data/scripts/data-standards/ws/README.md`。

## 阶段五：本机活库同步、后端测试、Playwright API 冒烟与审查（Tasks 6.1–6.3）

1. 编写 `scratch/ws-semantic-governance/sync_live_db.py`：
   - 停止正在运行的后端（如有）；
   - 保留活库治理/账号/流转规则/注册规范/CTX 命名空间/历史版本表，清理 94 条实验姓名族 DEC/49 OC/1 Property 与旧 1:1 衍生 VD/CD，灌入治理终态；
   - 单事务内断言保留表 100% 无损，提交后运行 `verify_governance.py` 全绿。
2. 运行后端 Java 守护与集成测试（`StandardInheritanceConformanceTest`、`AdministeredItemClosureConformanceTest`、`AssociationAnalyticsSqliteIntegrationTest`）。
3. 启动后端服务，执行 Playwright API 冒烟测试脚本（覆盖本 spec 全部验收场景：关联覆盖率、多跳一致性 `CD_MISMATCH`、外部标准/枚举/布尔/日期/数值/字符值域与概念域检索、详情与计量维度检查、DE 关联 DEC 检查）及实机 MCP 校验。
4. 执行全面代码与数据审查，更新 `.superpowers-memory/CURRENT_STATE.md` 与 session journal，向用户汇报结果并等待 `continue-archive`。
