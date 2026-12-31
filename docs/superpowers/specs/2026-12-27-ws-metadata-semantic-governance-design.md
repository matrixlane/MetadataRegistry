# WS/T 363/364-2023 衍生元数据全量语义治理 — 设计文档

日期：2026-12-27  
状态：已确认（2026-12-27）  
关联 OpenSpec 变更：`ws-metadata-semantic-governance`（待设计确认后创建）  
前置排查报告：[metadata-semantic-governance-report.md](file:///C:/Users/matri/.gemini/antigravity/brain/c28b09d5-789d-4acd-b75d-2d82b81a7714/metadata-semantic-governance-report.md)

---

## 1. 背景与治理目标

前期对本机活库（`C:\Users\matri\.metadata-registry\data\metadata-registry.db`）与仓库预置基准库（`data/metadata-registry.db`）的全量语义排查表明：系统内除源自 **WS/T 363-2023** 的 2,212 条数据元（`DE*`）与源自 **WS/T 364-2023** 的 300 条值域代码（`CV*`）本体外，其余 **1,856 条衍生值域（`VD*`）**、**2,157 条衍生概念域（`CD*`）** 及活库中独有的 **94 条姓名族数据元概念（`DEC`）/ 49 个对象类（`OC`）/ 1 个特性（`Property`）** 均按“1:1 机械镜像”或“局部实验”方式生成，存在 12 类严重的语义重复、职责错配、表示层污染与模型残缺问题。

经用户确认的 **5 项核心治理要求** 如下：

1. **全链路同步治理**：同步治理金库（`scratch/baseline-rebuild/golden-new.db`）、仓库双方言基准脚本（`data/scripts/data-standards/ws/{sqlserver,sqlite}/{10-main,20-derived}.sql`）、预置库（`data/metadata-registry.db`）与本机活库（`C:\Users\matri\.metadata-registry\data\metadata-registry.db`）。
2. **全量语义+单位+格式归并（方案 A）**：不仅归并 `S3` 外部国标、`S2` 内联枚举、`L` 布尔与 `D/DT/T` 日期时间值域，同时对 `S1` 字符型（751 条）与 `N` 数值型（372 条）按「语义领域 × 法定计量单位 × 表示格式」全面语义归并，并补齐计量类（`MeasureClass`）、维度（`Dimensionality`）与计量单位（`UnitOfMeasure`）。
3. **100% 忠实标准原文 + 强制勘误留痕**：WS/T 363-2023 的 2,212 条数据元本体与 WS/T 364-2023 的 300 条 `CV*` 值域本体原样不动；导入附加元属性（如 297 条 `CV*` 误标 `S2→S3`）予以修正；**凡涉及标准原文自身错误而必须更正之处，必须建立永久勘误档案并解释必须更正的理由，同时在数据库受管元数据中留痕**。
4. **全库同步推进概念层建模**：覆盖全部 2,212 条数据元，构建规范的对象类（`ObjectClass`）、特性（`Property`）与数据元概念（`DataElementConcept`）体系，实现跨表示共享 DEC（如 49 对代码/名称、12 对日期/日期时间）及 `DE → DEC → CD` 与 `DE → VD → CD` 100% 多跳一致。
5. **启用独立语义化标识符规范**：所有新衍生共享实体弃用单条 DE 4 段码（如 `VD02.01.040.00`），启用清晰、独立、无碰撞的新标识符规则。

---

## 2. 实现架构方案对比与推荐

| 维度 | 方案 A：声明式语义目录 + 确定性治理变换管线（推荐） | 方案 B：直接编写 SQL/Python 原地修补活库 | 方案 C：通过 REST/MCP 接口逐条调用在线改写 |
| :--- | :--- | :--- | :--- |
| **语义可审阅性** | **极高**：所有语义分类、合并映射、DEC/OC/Prop 体系、勘误条目均外置为可读 JSON/YAML 目录与 Markdown 勘误档案，先审后跑 | 低：语义逻辑硬编码在更新脚本中，难以逐项审阅与复用 | 中：调用日志零散，难以形成整体结构视图 |
| **多端一致性** | **100% 确定性一致**：单一金库 `golden-new.db` 生成 → 一次导出 SQL Server/SQLite 基准脚本 → 刷新预置库 → 原子同步活库 | 差：活库与 `data/scripts/` 极易漂移 | 差：只改活库，无法重生成 `data/scripts/` 与预置库 |
| **幂等与可回滚** | 固定 UUIDv5 + 全量备份 + 失败自动回滚 + 全表哈希/不变式门禁 | 难保证幂等，局部失败易留下半治理脏状态 | 跨数千 HTTP 事务无全局原子性 |
| **性能与验证** | 全量重建与四端同步数秒完成，支持空库脚本全量重放验收 | 快但缺乏空库端到端验收闭环 | 数千实体+关系调用耗时久且难以离线测试 |

**结论：采用方案 A（声明式语义目录 + 确定性治理变换管线）**。

整体数据流：

```text
WS/T 363-2023 & WS/T 364-2023 原文（34 份 PDF / 核验 CSV）
        │
        ▼
[1] 声明式语义治理目录（版本受控，人工可审阅）
    ├── catalog_standards_vd.json      （外部国标/行标值域与子集语义目录）
    ├── catalog_enum_vd.json           （S2 枚举值域归并、码值倒置与概念域映射）
    ├── catalog_uom_dim.json           （计量类 MC、维度 DIM、计量单位 UOM 及编码清洗）
    ├── catalog_described_vd.json      （L/D/DT/T/S1/N 通用与语义描述型值域目录）
    ├── catalog_cd.json                （全量概念域去污染名称、定义、跨表示聚合与维度绑定）
    ├── catalog_oc_prop_dec.json       （全库 2,212 条 DE 的对象类、特性、DEC 语义体系）
    └── errata_archive.json            （标准原文勘误条目 → 自动渲染 docs/data-governance/ws-2023-errata-archive.md）
        │
        ▼
[2] 确定性治理管线（govern_ws_semantics.py）
    输入：当前金库基线（含 2,212 DE + 300 CV 原样本体）+ 上述语义目录
    输出：治理后金库 golden-new.db（全量不变式门禁 PASS）
        │
        ├──▶ [3] 扩展导出器 gen_scripts_sqlserver.py（新增 OC/Prop/DEC/DEC-CD/MC/DIM/UOM/VMS 段落）
        │         ├── data/scripts/data-standards/ws/sqlserver/{10-main,20-derived}.sql
        │         └── data/scripts/data-standards/ws/sqlite/{10-main,20-derived}.sql
        ├──▶ [4] 刷新预置库 data/metadata-registry.db
        └──▶ [5] 原子同步活库 C:\Users\matri\.metadata-registry\data\metadata-registry.db
                  （先备份 .bak，保留活库治理配置/账号/用户数据，替换 WS 衍生层并校验不变式）
```

---

## 3. 核心规范设计

### 3.1 受保护标准本体边界与勘误留痕机制（决策 #3）

1. **原样受保护范围（逐字守护，零擅自改动）**：
   - **WS/T 363-2023 数据元（2,212 条 `DE*`）**：标识符（`DEaa.bb.ccc.dd`）、中文指称、中文定义、来源参考文档关联、指称-定义配对、原 UUID 全部保留不变；**仅更新其外键关联**（`value_domain_id` 改指归并后的规范值域，`data_element_concept_id` 关联到新建 DEC）。
   - **WS/T 364-2023 值域代码（300 条 `CV*`）**：标识符（`CVaa.bb.ccc`）、值域中文名称、全部允许值（`permissible_value`）编码与值含义（`value_meaning`）指称/定义、来源参考文档、原 UUID 全部保留不变；**仅修正导入时附加的 `data_type_id`**（297 条 `S2 → S3`，因 WS/T 364 原文不含数据类型列，且全部 >3 项码值）。
2. **原文错漏勘误原则与永久档案**：
   - 新增永久档案文件 **`docs/data-governance/ws-2023-errata-archive.md`**，每条勘误赋予唯一编号 `ERRATA-WS2023-NNN`，记录：
     - 涉及标准分册、条目编号与原文逐字摘录；
     - 问题分类（印刷错字 / OCR 格式错误 / 计量单位符号错误 / 跨标准缺失引用 / 数据类型标注矛盾 / 码值字符变体 / 既有同码两义裁决）；
     - 处置结论（**A. 原文保留、仅在衍生层纠偏** vs **B. 必须更正落库字段**）与**必须这么做的充分理由**；
     - 涉及记录的数据库标识符与验证方式。
   - 凡属必须更正落库字段的条目，在对应 `administered_item.explanatory_comment` 中写入 `[ERRATA-WS2023-NNN] ...` 溯源标记，确保库内与档案双向可查。
   - **已识别的首批勘误清单（均归档入册）**：
     - `ERRATA-WS2023-001`：297 条 `CV*` 导入附加属性 `data_type` 误标 `S2`（含 `CV03.00.202` 在 WS 363 原文误写 `S2` 但实有 13 项值，必须统一为 `S3 字符型（代码表）` 以符合 WS/T 363.1 定义“S2 列举值不超过 3 个”）；以及 `VD03.00.138.00`（仅 3 项值）由 `S3` 归正为 `S2`。
     - `ERRATA-WS2023-002`：8 处 `value_domain.format` OCR 错字（`Nl`→`N1`、`N3,l`→`N3,1`、`N4,l`→`N4,1`、`AN.10`→`AN..10`、`N.. 2`→`N..2`、`N. .2`→`N..2`）——必须在衍生值域的 `format` 中修正，否则破坏格式校验与数值归并；DE 本体不改。
     - `ERRATA-WS2023-003`：计量单位原文字符分裂与 OCR 错字（`ptmol/L`→`μmol/L`、`µmol/L`/`µg/L` U+00B5 → `μmol/L`/`μg/L` U+03BC、全角 `％`→`%`、`ml`→`mL`、`年`/`a` 归一）——DE 名称原样不动，衍生 `UnitOfMeasure` 与 `VD`/`CD` 必须使用统一法定单位符号。
     - `ERRATA-WS2023-004`：1 组枚举码值字符变体（`VD04.30.029.00` 原文 `I 期` ASCII 字母 vs `VD05.01.008.00` `Ⅰ期` 罗马数字）——归并至统一枚举值域时规范为 `Ⅰ期/Ⅱ期/Ⅲ期`。
     - `ERRATA-WS2023-005`：3 条 DE 跨标准引用缺失（`DE08.50.025.00`→`CV08.50.004`、`DE08.10.081.00`→`CV08.10.101`、`DE08.50.003.00`→`CV08.50.102` 已废止）——保留 `DE.value_domain_id = NULL`（不伪造标准未定义代码表），但为其补齐完整 DEC/OC/Property 与概念域。
     - `ERRATA-WS2023-006`：WS 363 原文笔误记录（`DE05.01.024.08 根本死忘原因西医疾病代码`、`DE02.01.030.99 其他场景身份证件类别代码`、`DE02.01.039.03 产前筛査医师姓名` 异体字 `査`、`DE05.01.066.00 肿瘤TNM分期代码` 误引 `ICD-O-3`）——DE 本体严格原样不动，衍生 `DEC`/`VD`/`CD` 采用规范汉字与正确临床语义，杜绝错误向下游扩散。
     - `ERRATA-WS2023-007`：承接并汇总既有 2026-10 同码两义与重印版勘误裁决（`CV03.00.203.4004`、`CV05.01.016.1702`、`CV09.00.101.0205`、`CV04.30.002` 等），使档案成为全量唯一事实源。

### 3.2 独立语义化标识符规范（决策 #5）

所有条目归属 `ws-` 命名空间，保持全局唯一，且 UUID 全部由 `uuid5(MINT_NS_GOV, "<type>:<identifier>")` 确定性生成（确保多次重建字节级一致）：

| 元数据实体 | 标识符格式 | 示例 | 说明 |
| :--- | :--- | :--- | :--- |
| 数据元（WS 363） | `DE<aa.bb.ccc.dd>` | `DE02.01.040.00` | **原样不变**（2,212 条） |
| 值域（WS 364） | `CV<aa.bb.ccc>` | `CV02.01.101` | **原样不变**（300 条） |
| 衍生值域 — 外部标准 | `VD.STD.<STD_CODE>` | `VD.STD.GBT2261.1`、`VD.STD.GB3304`、`VD.STD.GBT14396`、`VD.STD.GBT14396.R`、`VD.STD.GBT15657.B`、`VD.STD.GBT15657.Z` | 外部国标/行标/团标及其子集，独立于 DE |
| 衍生值域 — 内联枚举 | `VD.ENUM.<NNN>` | `VD.ENUM.001`（正常异常代码）、`VD.ENUM.002`（阴阳性代码-1阴2阳） | 3 位序号，同义码表复用 |
| 衍生值域 — 通用/语义描述型 | `VD.COM.<CAT>.<NNN>` | `VD.COM.BOOL.001`、`VD.COM.DATE.001`、`VD.COM.DT.001`、`VD.COM.TIME.001`、`VD.COM.STR.001`、`VD.COM.NUM.001` | 按数据类型大类编号 |
| 衍生允许值（仅 `VD.ENUM.*`） | `<VD标识符>.<CODE>` | `VD.ENUM.001.1`、`VD.ENUM.001.2` | 跟随新共享枚举值域 |
| 概念域 — 对应单个 `CV*` | `CD.CV.<aa.bb.ccc>` | `CD.CV.02.01.101`（身份证件类别） | 与唯一 `CV*` 对应时，名称去「代码/代码表」 |
| 概念域 — 跨值域共享/外部标准/枚举/描述 | `CD.STD.<CODE>` / `CD.ENUM.<NNN>` / `CD.COM.<NNN>` / `CD.SH.<NNN>` | `CD.STD.GBT2261.1`（生理性别）、`CD.STD.GB3304`（民族类别）、`CD.SH.001`（疾病严重程度，同时服务 `CV05.01.001` 与 `CV05.10.037`） | 完全去表示层词、跨表示聚合 |
| 计量类 / 维度 / 计量单位 | `MC.<NNN>` / `DIM.<NNN>` / `UOM.<NNN>` | `MC.001`（长度）、`DIM.001`（长度维度）、`UOM.001`（cm） | 构成 §7.4.5.3 三元闭环 |
| 对象类 / 特性 | `OC.<NNN>` / `PROP.<NNN>` | `OC.001`（人员）、`OC.002`（患者）、`PROP.001`（姓名） | 独立概念资产，全库复用 |
| 数据元概念 | `DEC.<PART>.<NNNN>` | `DEC.02.0001`（人员姓名）、`DEC.05.0001`（入院诊断西医疾病） | 按 WS 363 主类编码段分组，跨表示共享 |

### 3.3 四层核心元数据的语义治理规则

#### （1）值域层（ValueDomain）治理规则（方案 A）

- **命名禁令与规范**（遵循 ISO/IEC 11179-5:2015）：
  - 全部 1,856 条衍生值域**严禁以「值域」结尾**，严禁「代码值域」「编码值域」双后缀叠加；
  - 严禁夹带隶属于数据元/对象类的角色与场景前缀（如「新生儿」「儿童」「父亲」「母亲」「入院诊断」「出院诊断」）；
  - 命名格式为 `[语义限定词] + 表示词`（如 `生理性别代码`、`民族类别代码`、`西医疾病分类代码`、`中医病名代码`、`中医证候代码`、`布尔标志`、`公元纪年日期（D8）`、`人员姓名`、`货币金额（元）`）；
  - 每一条衍生值域必须具备完整、准确的中文 `definition`（说明取值集合、引用标准或格式约束）。
- **语义归并策略**：
  1. **外部标准 `S3`（101 条 → 约 28 条）**：同标准同语义轴合并（GB/T 2261.1 5→1、GB 3304 5→1、GB/T 4761 7→1、GB/T 2659 5→1、GB/T 6565 5→1、GB/T 8561 按 N2/N3 精简为 2 个同概念域值域）；**严格区分标准内正交子表与子集**（`GB/T 15657` 拆为「中医病名代码」12→1 与「中医证候代码」11→1；`GB/T 14396` 建主值域「疾病分类代码（ICD-10）」+ 显式子集「疾病分类代码（ICD-10 R 编码）」；职业病目录拆为「职业病分类代码」与「尘肺类别代码」；`ICD-O-3` 与 `TNM 分期` 保持独立不合并）。
  2. **内联枚举 `S2`（187 条 → 约 140 条）**：完全同码同义（19 组 63 条 → 19 条）与字符变体（`I 期/Ⅰ期` 2→1）安全合并；**码值倒置组（4 组）严禁合并值域**，以清晰后缀区分码序（如 `阴阳性定性结果代码（1阴2阳）` vs `阴阳性定性结果代码（1阳2阴）`），但汇聚到**同一个枚举概念域**；同时核对跨语境偶同码表（如 `贫血分级` vs `摄盐量分级`），确保概念域语义不混淆。
  3. **布尔 `L`（293 条 → 1 条）**：统一为 `VD.COM.BOOL.001 布尔标志`（`L`, `T/F`）。
  4. **日期/时间 `D`/`DT`/`T`（152 条 → 3 条）**：统一为 `VD.COM.DATE.001 日期（D8）`、`VD.COM.DT.001 日期时间（DT15）`、`VD.COM.TIME.001 时间（T6）`。
  5. **字符型 `S1`（751 条 → 约 45–60 条）**：
     - 强结构化语义字符域独立建域（如 `人员姓名(A..50)` 94→1、地址 6 级分量 `省/市/县/乡/村/门牌(AN..100)` 108→6、`西医疾病诊断名称(AN..100)` 23→1、`中医病名名称(AN..500)` 12→1、`中医证候名称(AN..500)` 11→1、`电话号码(AN..20)` 20→1、`身份证件号码(AN..18)` 6→1、`邮政编码(N6)` 6→1、`电子邮件地址(AN..70)` 3→1、`组织机构名称(AN..70)` 3→1、`组织机构代码(GB 11714, AN18)`、`检查检验项目代码(LOINC, AN..20)` 2→1、标准业务编号/流水号族等）；
     - 通用自由描述文本按「语义用途 × 长度格式」归一（如通用名称、临床描述文本、备注说明文本按 `AN..20/50/100/200/500/1000/2000/4000` 归并）。
  6. **数值型 `N`（372 条 → 约 80–110 条）**：按「**语义量纲 × 规范计量单位 × 格式精度**」归并（如 54 条 `N..10,2` 元费用金额 → 1 条 `货币金额（元，N..10,2）`；12 条 `N..8,2` ㎡ 面积 → 1 条；4 条 `N2..3` mmHg 血压 → 1 条；4 条 `N3,1` 视力值 → 1 条；同单位同精度计数/时长/年龄/体格测量/检验浓度分别归并），并全部结构化填充 `value_domain.unit_of_measure_id`。

#### （2）概念域（ConceptualDomain）与计量体系（MeasureClass / Dimensionality / UnitOfMeasure）

- **概念域命名规范**：100% 剔除「值域」「代码」「代码表」「编码」「编号」「标志」「标识」「日期时间」「（单位）」等表示层词与场景前缀，只保留纯粹抽象概念（如 `生理性别`、`民族类别`、`家庭关系`、`国家或地区`、`西医疾病`、`中医病名`、`中医证候`、`人员姓名`、`布尔真值`、`日历时间点`、`货币金额`、`长度`、`质量`、`时间长度`、`物质的量浓度`、`质量浓度`）。
- **跨表示聚合**：
  - 49 对「代码 + 名称」DE 的对应值域汇聚到同一个概念域（如 `西医疾病分类代码` + `西医疾病诊断名称` $\rightarrow$ `西医疾病`；`CV07.00.001` + `门（急）诊费用分类名称` $\rightarrow$ `门（急）诊费用分类`）；
  - 12 对（及全部 152 条）日期/日期时间值域汇聚到 `日历时间点`（时刻 `T6` 归 `日内时刻`）；
  - 4 组码值倒置的枚举值域共享同一个枚举概念域；
  - 值含义 100% 相同的 WS 364 `CV*` 对（`CV05.01.001` & `CV05.10.037`；`CV09.00.217` & `CV09.00.218`）共享同一概念域（同时保留两条 `CV*` 本体不动）；
  - 同量纲不同单位的数值值域（如 `元` & `万元`、`cm` & `mm`、`kg` & `g`、`mL` & `L`、`岁/年/月/d/h/min/s`）汇聚到同一个定量概念域及维度。
- **计量三元闭环（满足 §7.4.5.3 `ValueDomainAssociationValidator`）**：
  - 建立约 18–25 个 `MeasureClass`（长度、面积、体积/容积、质量、时间/时长、温度、压力、频率、货币、物质的量浓度、质量浓度、酶活性浓度、辐射剂量、无量纲比值/百分率、计数、评分等）、对应 `Dimensionality`（绑定 `dimensionality_measure_class`）及约 50–55 个去重清洗后的法定 `UnitOfMeasure`（绑定 `unit_of_measure_class`）；
  - 保证对任意有 `unit_of_measure_id` 的值域，其关联概念域的 `dimensionality_id` 非空且二者 `measure_class` 交集非空！
- **模型完整性补齐**：
  - 删除孤儿概念域 `CD-VD04.01.034.00`；
  - 为全部枚举概念域（`LocalEnumeratedConceptualDomain`）补建 `value_meaning_set` 行，使 `ECD ↔ ValueMeaning` 在数据层完整闭环；
  - 为全部概念域补写准确中文 `definition`。

#### （3）全库数据元概念（DEC）、对象类（OC）与特性（Property）体系（决策 #4）

- **清理旧实验残留**：移除活库中 94 条未闭环的 `CANDIDATE` 姓名族 DEC、49 个不规范 OC（含 3 个孤立 OC）与 1 个 Property，从统一的语义模型整体重建全库 2,212 条 DE 的概念层。
- **克制、规范的对象类体系（约 40–60 个核心 `ObjectClass`）**：
  - 遵循 ISO/IEC 11179-31 §3.38 定义（*a set of ideas, abstractions, or things in the real world that are identified with explicit boundaries and meaning and whose properties and behaviour follow the same rules*），只对稳定领域实体建对象类，**杜绝按单一业务动作制造角色爆炸**（如不再建 `取消医嘱者`、`停止医嘱者`、`通知到达人`、`Ⅰ助` 等对象类，统一归为 `人员` / `医务人员` / `医师` / `护士` 等核心对象类，而将「取消医嘱」「手术第一助手」作为 DEC 语义限定词）。
  - 覆盖 WS/T 363-2023 全部 16 个分册主题：人员/患者/孕产妇/儿童/新生儿/医务人员/家庭成员、医疗卫生机构/科室/用人单位/监督单位、健康史/家族史/暴露因素/生活方式、症状与体征/体格检查/临床辅助检查/实验室检验、医学诊断/医学评估、医疗计划与干预/手术操作/医嘱/随访/免疫接种、卫生费用、药品与医疗器械、病历文书/报告卡/卫生监督案件与项目等。
- **独立于表示的特性体系（约 100–160 个核心 `Property`）**：
  - 严格剥离表示词（如「代码」「名称」「日期」「标志」），只表达实体的抽象品质/特征（如 `姓名`、`生理性别`、`民族`、`国籍`、`出生时间`、`死亡时间`、`诊断疾病`、`诊断中医病名`、`诊断中医证候`、`检查结果`、`严重程度`、`异常状态`、`存在状态`、`费用金额`、`持续时长`、`发生次数`、`测量值`、`地址-省` 等）。
- **全库 DEC 建模与跨表示共享**：
  - 全部 2,212 条 DE 均挂接至明确、语义准确的 DEC（预计收敛至约 **1,950–2,080 条 DEC**，因 49 对代码/名称、12 对日期/日期时间、多单位同指标等天然共享同一 DEC）；
  - DEC 名称遵循 `[对象类/限定词] + [特性]`（不含表示词，如 `入院诊断西医疾病` 同时关联 `DE05.01.024.10 入院诊断西医疾病代码` 与 `DE05.01.025.10 入院诊断西医疾病名称`；`患者出生时间` 同时关联 `出生日期` 与 `出生日期时间`）；
  - 每条 DEC 必须完整绑定 `object_class_id`、`property_id` 与 `data_element_concept_domain`（关联至其下所有 DE 所用值域对应的 `conceptual_domain_id`），保证 `AssociationAnalyticsService` 多跳一致性核查 **100% `CONSISTENT`**（0 `MISMATCH`、0 `INCOMPLETE_CHAIN`）！
  - 注：3 条 `value_domain_id = NULL` 的 DE 仍具备完整 `DEC → CD` 概念层链接（仅缺少 WS 364 对应代码表，记入勘误 `ERRATA-WS2023-005`）。

---

## 4. 受管链闭环与基准管线同步方案

1. **受管链正交闭环（强制）**：
   - 全部新增/保留已标识条目（`DE`/`CV`/`VD`/`CD`/`PV`/`MC`/`DIM`/`UOM`/`OC`/`PROP`/`DEC`）均必须满足 ISO/IEC 11179-3:2023 §9.4.1.2 闭环：`item`（+ `concept` 若为 Concept 子类）→ `registered_item` → `administered_item`（`origin` 区分标准原样导入 vs 语义治理衍生；`stewardship_record` 挂接 WJW）→ `registration_state`（`STANDARD`，`effective_date = 2024-04-01`）→ `scoped_identifier`（`ws-` 命名空间）→ `scoped_identifier_lifecycle`（`PUBLISHED`）→ `registered_item_submission_record`。
   - 所有时间戳列一律按 `epoch 毫秒 INTEGER` 写入（遵循既定 E3 归一化规则，防 sqlite-jdbc 解析失败）；所有 UUID 列一律按 16 字节 `BLOB` 写入。
2. **导出管线扩展（`scratch/baseline-rebuild/gen_scripts_sqlserver.py`）**：
   - 扩展 `10-main.sql` / `20-derived.sql` 导出段，纳入新增非空表：`measure_class`、`dimensionality`、`dimensionality_measure_class`、`unit_of_measure`、`unit_of_measure_class`、`object_class`、`property`、`data_element_concept`、`data_element_concept_domain`、`value_meaning_set`；
   - 按拓扑 FK 顺序校验（父先子后）并更新头注行数断言，重新产出 SQL Server 与 SQLite 双方言 `10-main.sql`、`20-derived.sql`（`00-common.sql` 与 `30-governance.sql` 保持原语义稳定）。
3. **预置库与活库同步策略**：
   - 预置库 `data/metadata-registry.db`：备份后由治理完成的 `golden-new.db` 直接拷贝生成；
   - 本机活库 `C:\Users\matri\.metadata-registry\data\metadata-registry.db`：停止后端（若在运行）→ 生成带时间戳的完整 `.bak` 备份 → 保留活库治理/账号/用户配置数据（`account`/`individual`/`role`/`contact`/`registrar`/`registration_authority`/`registry_specification`/`namespace(CTX)`/`registration_transition_rule`/`flyway_schema_history`/`version_history` 等），将 WS 标准与衍生数据层原子替换为治理终态 → 重启后端并执行端到端验证。
4. **文档同步**：同步更新 `data/scripts/data-standards/ws/README.md`、`data/README.md` 与 `docs/data-governance/ws-2023-errata-archive.md`。

---

## 5. 验证与验收标准（10 项硬闸口）

1. **WS/T 363 & WS/T 364 本体保真断言**：2,212 条 DE 的标识符/指称/定义、300 条 CV 的标识符/指称/PV/VM 逐条与标准 CSV 核对，0 非勘误漂移。
2. **勘误留痕完整性**：所有勘误项在 `docs/data-governance/ws-2023-errata-archive.md` 与库表 `explanatory_comment` 双向完整对应。
3. **值域语义与命名门禁**：全部衍生 `VD*` 中，以「值域」结尾数 = 0、「代码值域」数 = 0、空定义数 = 0、格式 OCR 错字数 = 0、完全同码同义重复枚举组 = 0、同标准同语义轴重复外部国标组 = 0；300 条 `CV*` 全部 `data_type = S3`。
4. **概念域语义与命名门禁**：全部 `CD*` 中，含「值域/代码/代码表/编码/标志/（单位）」数 = 0、空定义数 = 0、孤儿 CD 数 = 0；全部 `LocalEnumeratedConceptualDomain` 具备完整 `value_meaning_set`。
5. **计量三元闭环门禁（§7.4.5.3）**：全部带 `unit_of_measure_id` 的值域，其 UoM 与关联 CD 的 Dimensionality 间 `measure_class` 交集 100% 非空；全部 UoM 均至少关联 1 个 `MeasureClass`。
6. **全库 DEC 与多跳一致性门禁**：2,212 条 DE 100% 关联 DEC；全部 DEC 100% 具备 `object_class_id`、`property_id` 与 `data_element_concept_domain`；0 孤立 OC / 0 孤立 Property；2,209 条带 VD 的 DE 在多跳核查（`DE→VD→CD` ∈ `DE→DEC→CD`）中 100% `CONSISTENT`。
7. **受管链与全表 FK 闭环门禁**：`AdministeredItemClosureConformanceTest` 语义查询 0 违例；全表 80+ 组 FK 子集校验 0 违例；`Concept` 全部子类基表行 0 缺失；时间戳列 0 TEXT 残留。
8. **脚本重放与幂等门禁**：在全新空 SQLite 库顺序执行 `00-common` → `10-main` → `20-derived` → `30-governance` 并重复执行第二遍，零报错且两轮行数/哈希逐字节一致；同时校验 SQL Server 脚本语法、全限定 schema（`mdr.*`/`ext.*`）与拓扑 FK 顺序。
9. **后端测试与实机 API/MCP 验证**：运行 `StandardInheritanceConformanceTest`、`AdministeredItemClosureConformanceTest`、`AssociationAnalyticsSqliteIntegrationTest` 等目标测试全绿；在活库上通过后端 REST API 及 MCP 工具（`get-association-coverage`、`query-association-links`、`search-metadata`、`get-item-detail`）验证覆盖率与多跳一致性实测通过。
10. **可重复构建验证**：治理管线与导出脚本连续两次重跑，产物内容哈希确定性一致。

---

## 增补阶段（2026-12-30 已确认）：上游标准值域与布尔值域枚举化治理

### 背景与问题
在第一阶段治理后，33 个引用上级国家标准/行业标准的衍生值域（`VD.STD.*`，覆盖 109 条 DE）因 WS/T 363-2023 正文仅写标准名称而未内联码表，仍全部停留在 `DescribedValueDomain`（描述型值域）；另 `VD.COM.BOOL.001`（`L` 布尔型，`T/F`，覆盖 293 条 DE）亦为描述型值域。依据 **ISO/IEC 11179-31:2023** §7.4.2.11（`Local_Enumerated_Value_Domain`）、§7.4.2.13（`Reference_Enumerated_Value_Domain`）与 §7.4.5.2.1（值域与概念域子类型一一对应），有限代码表不应停留在描述型值域。

### 已确认决策（2026-12-30）
1. **33 个 `VD.STD.*` 三层分级**（经逐项核验现行国家/行业标准原文后的精确归类）：
   - **本地枚举型 (`LOCAL_ENUMERATED`) — 16 个 `VD.STD.*` + 1 个 `VD.COM.BOOL.001` = 共 17 个**：中小型固定国标/行标代码表与布尔值域，全部转为 `LocalEnumeratedValueDomain` ↔ `LocalEnumeratedConceptualDomain`，从**现行有效最新版标准**补全完整 `PermissibleValue`、`PermissibleValueSet`、`ValueMeaning`、`ValueMeaningSet` 与 `PermissibleValueMeaning`：
     - `VD.COM.BOOL.001`（WS/T 363.1-2023 `T/F`，2 项：`T` 真（是）、`F` 假（否））
     - `VD.STD.GBT2261.1`（GB/T 2261.1-2003，4 项：`0`/`1`/`2`/`9`）
     - `VD.STD.GBT2261.2`（GB/T 2261.2-2003，8 项：`10`–`90`）
     - `VD.STD.GBT2261.4`（GB/T 2261.4-2003，13 项：`11`–`90`）
     - `VD.STD.GB3304`（GB/T 3304-1991，56 项：`01`–`56`，`36` 规范为「毛南族」）
     - `VD.STD.GBT4761`（GB/T 4761-2008 完整 2 位代码，`01`–`99`）
     - `VD.STD.GBT4658`（GB/T 4658-2006 完整 2 位代码，`10`–`90`）
     - `VD.STD.GBT12404`（GB/T 12404-1997，12 项 `10`–`90`；衍生 format 记勘误修正为 `N2`）
     - `VD.STD.GBT12402`（GB/T 12402-2000 完整 3 位代码，`100`–`900`）
     - `VD.STD.GBT6864`（GB/T 6864-2003，57 项 `0`/`1`/`2`/`201`–`444`；衍生 format 记勘误修正为 `N..3`）
     - `VD.STD.GBT18201`（GB/T 18201-2000 条款编号 `4.1.1`–`4.4.2`，24 项，勘误注明标准废止及 `GBZ 112-2017`/`职业病分类和目录` 衔接）
     - `VD.STD.OCCDIS`（国卫疾控发[2013]48号 10 大类 `01`–`10`，注日期引用，勘误注明 2024 年 39 号文演进）
     - `VD.STD.OCCDIS.PNEU`（国卫疾控发[2013]48号 第一类（一）尘肺病 13 种 `01`–`13`；衍生 format 记勘误修正为 `N..2`）
     - `VD.STD.GBT2659`（GB/T 2659.1-2022 修改采用 ISO 3166-1:2020，249 项 3 位数字代码）
     - `VD.STD.GBT8561.L2`（GB/T 8561-2001 2 位专业系列代码，56 项，复用 `CD.STD.GBT8561` 值含义）
     - `VD.STD.GBT8561.L3`（GB/T 8561-2001 3 位专业技术职务细目代码，292 项，修正旧表 `400`–`405`/`040`/`370`）
     - `VD.STD.WS218`（WS 218-2002 现行发布版，215 项 `A`–`Q900`，经本地原件核校）
   - **引用枚举型 (`REFERENCE_ENUMERATED`) — 15 个 `VD.STD.*`**：超大型/动态更新/面分类组合式外部权威标准（`GB/T 6565`、`GB/T 4754`、`GB/T 16835`、`GB/T 2260`、`GB/T 14396` 及其 `.EXT`/`.NEO`/`.R` 子集、`GB/T 15657` 病名/证候、`ICD-O-3`、`T/CHIA 001`、`LOINC`、以及经实证核验为 4 位面分类组合编码的 `GB/T 12403-1990` 与年度动态修订的 `WSDEPT` 统计调查制度 1.5.21），全部转为 `ReferenceEnumeratedValueDomain` ↔ `ReferenceEnumeratedConceptualDomain`，规范填写 `permitted_values_fieldname`。
   - **保留描述型 (`DESCRIBED`) — 2 个 `VD.STD.*`**：非枚举编制规则/组合语法（`VD.STD.GB11714`、`VD.STD.TNM`）。
2. **§7.4.5.2.1 跨子类型配对一致性**：原与 `CD.STD.*` 共享概念域的 **8 个 `S1` 描述型名称值域**（`VD.COM.STR.008`–`015`）改绑各自配对 `DescribedConceptualDomain`，其共享 `DEC` 同时关联对应 `ReferenceEnumeratedConceptualDomain`（或 `LocalEnumeratedConceptualDomain`）与 `DescribedConceptualDomain`，确保 100% 子类型一致与 `CD_MISMATCH = 0`。
3. **四端管线扩展**：`gen_scripts_sqlserver.py`、`sync_live_db.py`、`verify_governance.py` 扩展支持 `reference_enumerated_value_domain` 与 `reference_enumerated_conceptual_domain` 两张表，勘误档案新增 `ERRATA-WS2023-008` 记录所有上游标准现行版本与格式/勘误依据。
