# 2026-12-28 — WS/T 363/364-2023 衍生元数据全量语义治理

- **OpenSpec 变更**：`ws-metadata-semantic-governance`（已完成开发、验证与审查，待用户 `continue-archive`）
- **设计文档**：`docs/superpowers/specs/2026-12-27-ws-metadata-semantic-governance-design.md`
- **实施计划**：`docs/superpowers/plans/2026-12-28-ws-metadata-semantic-governance.md`
- **永久勘误档案**：`docs/data-governance/ws-2023-errata-archive.md`（`ERRATA-WS2023-001`–`007`）

## 核心成果

1. **标准本体 100% 原样保真**：2,212 条 WS/T 363-2023 数据元与 300 条 WS/T 364-2023 `CV*` 值域本体逐条与治理前备份比对零漂移；297 条 `CV*` 导入附加数据类型 `S2→S3` 及 8 处 OCR 格式错字、计量单位字符分裂、`I 期/Ⅰ期` 变体、3 条缺失 CV 引用等全部录入永久勘误档案并在库内 `explanatory_comment` 双向留痕（333 条）。
2. **衍生元数据全量语义治理（方案 A）**：
   - 衍生值域由 **1,856 → 409**（`-78.0%`；外部标准 33 + 枚举 143 + 描述型 233），全量启用独立语义标识符（`VD.STD.*`/`VD.ENUM.*`/`VD.COM.*`），0 条「值域」后缀、0 条空定义、0 条重名、0 处 OCR 格式错字；
   - 概念域由 **2,157 → 510**（`-76.4%`；428 枚举 + 82 描述），100% 清除表示层污染词、清理孤儿 `CD-VD04.01.034.00`、补全 4,514 行 `value_meaning_set`、100% 满足 §7.4.5.2.1 子类型一致；
   - 计量三元体系：20 `MeasureClass` / 20 `Dimensionality` / 60 法定 `UnitOfMeasure`，100% 满足 §7.4.5.3 非空交集不变式；
   - 全库概念层：26 `ObjectClass` / 36 `Property` / 2,144 `DataElementConcept`（覆盖 2,212/2,212 DE，68 个跨表示共享 DEC 含 49/49 代码-名称对与 12/12 日期-日期时间对），2,209 条带值域 DE 多跳核查 **100% `CONSISTENT`**（`MISMATCH = 0`）。
3. **四端全链路同步与验证**：
   - 金库 `golden-new.db` 双轮构建内容哈希逐字节一致（`08a5cded...`），10/10 闸口全绿；
   - `gen_scripts_sqlserver.py` 扩展导出 10 张新非空标准表（活库 141 条 FK 拓扑校验通过），生成 SQL Server/SQLite `10-main.sql`/`20-derived.sql`，空 SQLite 容器双轮重放逐字节一致（`361e1a0f...`）并通过 10/10 闸口；
   - 预置库 `data/metadata-registry.db` 刷新并通过 10/10 闸口；
   - 本机活库备份并原子同步（21 张运行期治理/账号/流转规则/Flyway 表 100% 无损），10/10 闸口全绿；
   - Java 守护/集成测试（3 类）全绿；Playwright API 冒烟测试 `metadata-registry-ui/e2e/ws-semantic-governance-api.spec.ts` **4/4 全绿**（7.4s）；实机 MCP 工具（`get-association-coverage`、`query-association-links`、`search-metadata`）验证全部达标。


---

## 2026-12-30 Phase 2 增补：上游标准值域与布尔值域枚举化治理

### 背景与用户决策
用户指出 `VD.STD.GBT2261.1` 等存在上级标准却停留在描述型值域、缺少允许值的问题，并确认四项决策：
1. **三层分级**：16 个中小型现行国标/行标 + `VD.COM.BOOL.001`（共 17 个）转为 `LocalEnumeratedValueDomain` ↔ `LocalEnumeratedConceptualDomain` 并补全完整权威允许值（共新增 1,171 条允许值 / 1,115 条值含义，其中 `GBT8561.L2`/`L3` 复用 56 条系列值含义）；15 个超大型/动态/面分类外部标准（含实证核验为 4 位面分类组合码的 `GB/T 12403-1990` 与年度动态修订的 `WSDEPT 1.5.21`）转为 `ReferenceEnumeratedValueDomain` ↔ `ReferenceEnumeratedConceptualDomain`（均具非空 `permitted_values_fieldname`）；仅 2 个非枚举编制规则/语法标准（`VD.STD.GB11714`、`VD.STD.TNM`）保持描述型。
2. **现行权威版本口径**：严格按 WS/T 363.1-2023 §2，升级 `GB/T 2659.1-2022`（249 项）、`GB/T 4658-2006`（40 项）、`GB/T 4761-2008` 完整 2 位（84 项）、`GB/T 12402-2000` 完整 3 位（35 项），注日期引用 `国卫疾控发[2013]48号` 按该版枚举并注明 2024 年 39 号文演进；纠偏参考旧表错字（`36 毛南族`、`352 军事硕士专业学位`、`GB/T 8561` `040/370/400–405/612`）；登记 `ERRATA-WS2023-008` 至永久勘误档案 `docs/data-governance/ws-2023-errata-archive.md`（v1.1）。
3. **跨子类型合规（§7.4.5.2.1）**：将原与 `CD.STD.*` 共享的 8 个 `S1` 描述型名称值域拆分为 7 个配对 `DescribedConceptualDomain`，并由对应共享 `DEC` 双向关联 `RECD + DCD`，确保 `CD_MISMATCH = 0`。
4. **四端同步与验证**：全量更新金库、SQL Server & SQLite 双方言脚本（纳入 `reference_enumerated_value_domain` 与 `reference_enumerated_conceptual_domain`）、预置库与本机活库。

### 实测验证结果
- `build_std_pvs.py` + `build_catalogs.py` + `test_catalogs.py`：**ALL PASS**（17 张权威码表 1,171 PVs，15 引用枚举，2 描述型）。
- `govern_ws_semantics.py --check-determinism`：双跑摘要一致 `9155d29f3e94604d0d4e3c04617a44d1472e18352af881b856d1a326950896e7`。
- `verify_governance.py`：**金库 / 预置库 / 本机活库 / SQLite 重放库 均 10/10 全绿**（`LEVD=460 / REVD=15 / DVD=234`，`LECD=444 / RECD=13 / DCD=60`，`PV=5,710`，`VMS=5,629`，`RI=AI=11,464`，`multihop_mismatch=0`）。
- `verify_scripts_replay.py`：SQLite 空库两轮重放逐字节一致（`79b9fed4a096125ec4d87556...`）；SQL Server `10-main.sql` 43 张 + `20-derived.sql` 20 张全限定 `mdr.*`/`ext.*`，含全部 12 张新增表，0 未限定，141-FK 拓扑通过。
- Java Maven 测试：`StandardInheritanceConformanceTest` (3/3)、`AdministeredItemClosureConformanceTest` (7/7)、`AssociationAnalyticsSqliteIntegrationTest` (4/4) 全绿。
- Playwright API 冒烟 `ws-semantic-governance-api.spec.ts`：**5/5 PASSED (8.0s)**（含 `VD.STD.GBT2261.1` 4 项、`VD.STD.GB3304` 56 项、`VD.COM.BOOL.001` 2 项、`VD.STD.GBT14396` `REFERENCE_ENUMERATED`/`icd10_code`、`VD.STD.GB11714` `DESCRIBED`）。
- 实机 MCP（`:18201`）：`get-association-coverage` 覆盖率全达标，`CD_MISMATCH = 0`，`totalElements = 11,464`。
- OpenSpec 严格校验：`openspec validate ws-metadata-semantic-governance --strict` 通过（22/22 tasks 完成）。
