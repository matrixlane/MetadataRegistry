# Item Table Enum Header Filter Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 让 11 个元数据项目（Item）实体列表页的类型与注册状态枚举列支持点击表头筛选（服务端跨页过滤、多选 OR、多条件 AND、顶部重置一次恢复）。

**Architecture:** 前端在共享 `DataTablePage.vue` 接入 Element Plus `filter-change`（列设 `column-key` + `:filters`、不设 `filter-method`），将非空多选值逗号拼接并入查询参数并重置 `page=1`；后端新增 `ItemListFilters` 用 `AdministeredItem.registrationState.registrationStatus` 的 `EXISTS` 相关子查询构造 `Specification`，11 个列表接口新增可选 `String status` 参数并保留旧 `list` 重载（Controller 在解析结果为空时调旧重载）。

**Tech Stack:** Java 17+/Spring Boot/Spring Data JPA Criteria、Maven（`mvn test` 生命周期）、Vue 3 `<script setup>` + TypeScript + Element Plus 2.8.5、Vitest 4、Playwright、内置浏览器 `mcp__desktop_browser__run`。

## Global Constraints

- 语言：所有技术文档与 OpenSpec 产物使用简体中文；代码标识符保持英文。
- 已确认方案：方案 A（11 个同构 Item 列表：概念域、值域各接 `type`+`status`；数据元、数据元概念、对象类、特性、数据类型、数据类型方案、值含义、上下文、命名规范接 `status`）。不接 `AdministeredItemList`、`WorkspaceView`。
- 状态文案：`registrationStatus.INCOMPLETE` 中文仍为「不完整」，筛选项文字与单元格一致；不新增标准条款解释性 tooltip。
- 零 schema / 零 Flyway / 零实体继承与 JPA 映射变更；受管链测试数据经 JPA 级联 + 完整 `AdministeredItem`/`ScopedIdentifier`/`RegistrationState` 夹具建立，不造半截链。
- 索引新鲜度与 GitNexus：编辑前 `impact` 已完成（类级 LOW/MEDIUM/UNKNOWN 已用 Grep 核实；`byType` 方法级 CRITICAL 已告警用户并经 Grep 确认仅 2 处内部直接调用）。提交前若执行 commit 须先 `detect_changes`；**本项目规则：用户未要求 git commit，本计划不执行任何 git commit / git add**（替代收尾步骤为 `git diff` 范围核对 + 勾选 OpenSpec `tasks.md`）。
- 并行未提交改动保护：只用最小唯一锚点 `Edit` 增量修改，绝不 `git checkout`/`git restore` 或整文件覆盖已有未提交文件（多个目标 Vue 页含并行 `useAutoOpenEdit` 改动）。
- 验证隔离：不中断或写入用户 `18001`（PID 104276）正在运行的实例与活库；运行态验证在 `scratch/item-table-enum-header-filter/` 下使用独立 SQLite 副本库、独立端口后端（`18086`）与独立前端端口。
- Maven 命令约束：走 `mvn test` 生命周期（不可 surefire:integration-test 直调）；多模块带 `-pl metadata-registry-web -am` 与 `-Dtest=...` 时必须加 `-Dsurefire.failIfNoSpecifiedTests=false`。

## 文件结构映射

- **后端新增**：
  - `metadata-registry-web/src/main/java/io/github/matrixlane/metadataregistry/web/service/ItemListFilters.java` — 状态参数解析与 `byRegistrationStatuses` 子查询 Specification。
  - `metadata-registry-web/src/test/java/io/github/matrixlane/metadataregistry/web/service/ItemListFiltersTest.java` — 纯单元测试。
  - `metadata-registry-web/src/test/java/io/github/matrixlane/metadataregistry/web/service/ItemListStatusFilterIntegrationTest.java` — SQLite JPA + MockMvc 集成测试（覆盖 11 个端点契约与组合/分页/400/SQLite 表连接上限）。
- **后端修改**（每个文件仅改 `list` 方法与必要 import；CD/VD 额外改 `byType` 并加私有 `bySingleType`）：
  - 11 个 Controller：`ConceptualDomainController`、`ValueDomainController`、`DataElementController`、`DataElementConceptController`、`ObjectClassController`、`PropertyController`、`DataTypeController`、`DataTypeSchemeController`、`ValueMeaningController`、`ContextController`、`NamingConventionController`（均位于 `metadata-registry-web/src/main/java/io/github/matrixlane/metadataregistry/web/controller/`）。
  - 11 个 Service：上述同名去 `Controller` 换 `Service`（位于 `.../web/service/`）。
- **前端新增**：
  - `metadata-registry-ui/src/constants/registrationStatus.ts` — `REGISTRATION_STATUS_VALUES` 与 `buildRegistrationStatusFilters(t)`。
  - `metadata-registry-ui/src/views/__tests__/enumHeaderFilters.spec.ts`（或放 `src/components/enumHeaderFiltersPages.spec.ts`，本计划用 `metadata-registry-ui/src/views/enumHeaderFilters.spec.ts`）— 参数化挂载/检查 11 个列表页列定义。
- **前端修改**：
  - `metadata-registry-ui/src/components/DataTablePage.vue`、`DataTablePage.spec.ts`
  - `metadata-registry-ui/src/types/common.ts`（`PageQuery` 补 `type?: string` 及 `status` 注释）
  - 11 个 Vue 列表页：`conceptual-domain/ConceptualDomainList.vue`、`value-domain/ValueDomainList.vue`、`data-element/DataElementList.vue`、`data-element-concept/DataElementConceptList.vue`、`object-class/ObjectClassList.vue`、`property/PropertyList.vue`、`data-type/DataTypeList.vue`、`data-type-scheme/DataTypeSchemeList.vue`、`value-meaning/ValueMeaningList.vue`、`context/ContextList.vue`、`naming-convention/NamingConventionList.vue`（均在 `metadata-registry-ui/src/views/` 下）。
- **冒烟与验证脚本**（落盘在 `metadata-registry-ui/e2e/` 以便使用既有 `@playwright/test` 运行器，或在 `scratch/item-table-enum-header-filter/` 下用独立 `playwright.config.ts` 运行；本计划使用隔离目录 `scratch/item-table-enum-header-filter/` 存放 `api-smoke.spec.ts` 与 `ui-smoke.spec.ts`，通过 `--config` 指定独立配置，避免污染现有 E2E 套件）。

---

## Task 1: 后端 `ItemListFilters` 解析与 Specification（红 → 绿）

**Files:**
- Create: `metadata-registry-web/src/test/java/io/github/matrixlane/metadataregistry/web/service/ItemListFiltersTest.java`
- Create: `metadata-registry-web/src/main/java/io/github/matrixlane/metadataregistry/web/service/ItemListFilters.java`

**Interfaces:**
- Produces:
  - `public static List<RegistrationStatus> ItemListFilters.parseRegistrationStatuses(String raw)`
  - `public static <T extends Item> Specification<T> ItemListFilters.byRegistrationStatuses(Collection<RegistrationStatus> statuses)`

- [ ] **Step 1: 写失败测试 `ItemListFiltersTest`**

完整文件内容：

```java
package io.github.matrixlane.metadataregistry.web.service;

import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ItemListFiltersTest {

    @Test
    void parseRegistrationStatuses_blankOrEmpty_returnsEmptyList() {
        assertThat(ItemListFilters.parseRegistrationStatuses(null)).isEmpty();
        assertThat(ItemListFilters.parseRegistrationStatuses("")).isEmpty();
        assertThat(ItemListFilters.parseRegistrationStatuses("   ")).isEmpty();
        assertThat(ItemListFilters.parseRegistrationStatuses(" , , ")).isEmpty();
    }

    @Test
    void parseRegistrationStatuses_singleValue_returnsSingleton() {
        assertThat(ItemListFilters.parseRegistrationStatuses("INCOMPLETE"))
                .containsExactly(RegistrationStatus.INCOMPLETE);
    }

    @Test
    void parseRegistrationStatuses_multiValue_trimsUppercasesDeduplicatesAndKeepsOrder() {
        assertThat(ItemListFilters.parseRegistrationStatuses(" incomplete , recorded ,INCOMPLETE,, "))
                .containsExactly(RegistrationStatus.INCOMPLETE, RegistrationStatus.RECORDED);
    }

    @Test
    void parseRegistrationStatuses_invalidToken_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> ItemListFilters.parseRegistrationStatuses("NOT_A_STATUS"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("NOT_A_STATUS");
        assertThatThrownBy(() -> ItemListFilters.parseRegistrationStatuses("INCOMPLETE,BOGUS"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("BOGUS");
    }

    @Test
    void byRegistrationStatuses_nullOrEmpty_returnsNullSpecification() {
        assertThat(ItemListFilters.byRegistrationStatuses(null)).isNull();
        assertThat(ItemListFilters.byRegistrationStatuses(List.of())).isNull();
    }
}
```

- [ ] **Step 2: 运行测试确认 RED（`ItemListFilters` 尚不存在）**

Run: `mvn -pl metadata-registry-web -am test -Dtest=ItemListFiltersTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: BUILD FAILURE / COMPILATION ERROR，提示找不到符号 `ItemListFilters`。

- [ ] **Step 3: 写最小实现 `ItemListFilters.java`**

完整文件内容：

```java
package io.github.matrixlane.metadataregistry.web.service;

import io.github.matrixlane.metadataregistry.commonfacilities.basicandcore.core.Item;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.AdministeredItem;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class ItemListFilters {

    private ItemListFilters() {
    }

    public static List<RegistrationStatus> parseRegistrationStatuses(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        Set<RegistrationStatus> statuses = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String token = part.trim().toUpperCase(Locale.ROOT);
            if (token.isEmpty()) {
                continue;
            }
            try {
                statuses.add(RegistrationStatus.valueOf(token));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("无效的注册状态: " + part.trim(), ex);
            }
        }
        return List.copyOf(statuses);
    }

    public static <T extends Item> Specification<T> byRegistrationStatuses(Collection<RegistrationStatus> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            return null;
        }
        List<RegistrationStatus> values = List.copyOf(statuses);
        return (root, query, cb) -> {
            Subquery<UUID> subquery = query.subquery(UUID.class);
            Root<AdministeredItem> ai = subquery.from(AdministeredItem.class);
            subquery.select(ai.get("item").get("id")).where(cb.and(
                    cb.equal(ai.get("item").get("id"), root.get("id")),
                    ai.get("registrationState").get("registrationStatus").in(values)
            ));
            return cb.exists(subquery);
        };
    }
}
```

- [ ] **Step 4: 运行测试确认 GREEN**

Run: `mvn -pl metadata-registry-web -am test -Dtest=ItemListFiltersTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: BUILD SUCCESS，`Tests run: 5, Failures: 0, Errors: 0, Skipped: 0`。

- [ ] **Step 5: 记录进度（不执行 git commit）**

用 `git diff --stat` 核对仅新增上述两文件，勾选 OpenSpec `tasks.md` 对应项。

---

## Task 2: 后端 `list` 重载、Controller `status` 参数与 `byType` 多值（红 → 绿）

**Files:**
- Create: `metadata-registry-web/src/test/java/io/github/matrixlane/metadataregistry/web/service/ItemListStatusFilterIntegrationTest.java`
- Modify: 11 个 Controller 与 11 个 Service（精确清单见 Global Constraints / 下表）。

**Interfaces:**
- Consumes: Task 1 的 `ItemListFilters.parseRegistrationStatuses(String)`、`ItemListFilters.byRegistrationStatuses(Collection<RegistrationStatus>)`。
- Produces（供后续调用方与冒烟测试使用）：
  - 9 个普通服务：`list(String keyword, List<RegistrationStatus> statuses, Pageable pageable)`（旧 `list(String, Pageable)` 委托并传 `List.of()`）。
  - CD/VD 服务：`list(String keyword, String type, List<RegistrationStatus> statuses, Pageable pageable)`（旧 `list(String, String, Pageable)` 委托并传 `List.of()`）；`byType(String)` 支持逗号多值。
  - 11 个 HTTP GET 端点：新增可选 `status` 查询参数（逗号分隔枚举码，非法值 400 + `code=400`）。

### Step 2.1 写集成测试并确认 RED

- [ ] **Step 1: 写失败集成测试 `ItemListStatusFilterIntegrationTest`**

完整文件内容：

```java
package io.github.matrixlane.metadataregistry.web.service;

import io.github.matrixlane.metadataregistry.commonfacilities.basicandcore.core.Item;
import io.github.matrixlane.metadataregistry.commonfacilities.basicandcore.predefinedtypes.Sign;
import io.github.matrixlane.metadataregistry.commonfacilities.designationanddefinition.Designation;
import io.github.matrixlane.metadataregistry.commonfacilities.identification.ScopedIdentifier;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.AdministeredItem;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationState;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import io.github.matrixlane.metadataregistry.dataspecification.ConceptualDomain;
import io.github.matrixlane.metadataregistry.dataspecification.DataElement;
import io.github.matrixlane.metadataregistry.dataspecification.DataType;
import io.github.matrixlane.metadataregistry.dataspecification.DescribedConceptualDomain;
import io.github.matrixlane.metadataregistry.dataspecification.DescribedValueDomain;
import io.github.matrixlane.metadataregistry.dataspecification.LocalEnumeratedConceptualDomain;
import io.github.matrixlane.metadataregistry.dataspecification.ValueDomain;
import io.github.matrixlane.metadataregistry.web.common.ApiCodes;
import io.github.matrixlane.metadataregistry.web.repository.ConceptualDomainRepository;
import io.github.matrixlane.metadataregistry.web.repository.DataElementRepository;
import io.github.matrixlane.metadataregistry.web.repository.DataTypeRepository;
import io.github.matrixlane.metadataregistry.web.repository.ValueDomainRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.config.import=",
        "spring.jpa.mapping-resources=orm/orm-sqlite.xml",
        "spring.datasource.url=jdbc:sqlite:file:item-status-filter-it?mode=memory&cache=shared",
        "spring.datasource.driver-class-name=org.sqlite.JDBC",
        "spring.datasource.username=",
        "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.community.dialect.SQLiteDialect",
        "spring.jpa.properties.hibernate.default_schema=main",
        "app.seed.demo-data.enabled=false"
})
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@Transactional
class ItemListStatusFilterIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private DataElementRepository dataElementRepository;
    @Autowired private ValueDomainRepository valueDomainRepository;
    @Autowired private ConceptualDomainRepository conceptualDomainRepository;
    @Autowired private DataTypeRepository dataTypeRepository;
    @Autowired private DataElementService dataElementService;
    @Autowired private ValueDomainService valueDomainService;
    @Autowired private ConceptualDomainService conceptualDomainService;

    @MockBean private SystemSettingService systemSettingService;

    private DataType stringType;

    @BeforeEach
    void setUp() {
        when(systemSettingService.isInitialized()).thenReturn(true);
        stringType = new DataType();
        designate(stringType, "过滤测试文本型");
        stringType = dataTypeRepository.save(stringType);

        dataElementRepository.save(newDataElement("DE-FLT-INC-1", "AlphaIncOne", RegistrationStatus.INCOMPLETE));
        dataElementRepository.save(newDataElement("DE-FLT-INC-2", "AlphaIncTwo", RegistrationStatus.INCOMPLETE));
        dataElementRepository.save(newDataElement("DE-FLT-INC-3", "BetaIncThree", RegistrationStatus.INCOMPLETE));
        dataElementRepository.save(newDataElement("DE-FLT-REC-1", "AlphaRecOne", RegistrationStatus.RECORDED));
        dataElementRepository.save(newDataElement("DE-FLT-REC-2", "AlphaRecTwo", RegistrationStatus.RECORDED));
        dataElementRepository.save(newDataElement("DE-FLT-STD-1", "GammaStdOne", RegistrationStatus.STANDARD));
        dataElementRepository.save(newUnmanagedDataElement("DE-FLT-NONE-1", "AlphaNoStatus"));

        conceptualDomainRepository.save(newConceptualDomain("CD-FLT-DES-1", "AlphaDescCd", RegistrationStatus.INCOMPLETE, false));
        conceptualDomainRepository.save(newConceptualDomain("CD-FLT-LOC-1", "AlphaLocCd", RegistrationStatus.INCOMPLETE, true));
        conceptualDomainRepository.save(newConceptualDomain("CD-FLT-LOC-2", "BetaLocCd", RegistrationStatus.RECORDED, true));
    }

    @Test
    void dataElement_list_singleStatus_filtersServerSideWithAccurateTotalAcrossPages() {
        Page<?> first = dataElementService.list(null, List.of(RegistrationStatus.INCOMPLETE), PageRequest.of(0, 2));
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.getContent()).hasSize(2);
        assertThat(first.getContent()).allSatisfy(r -> {
            Object meta = ((io.github.matrixlane.metadataregistry.web.dto.dataelement.DataElementResponse) r).meta();
            assertThat(meta).extracting("registrationStatus").returns(RegistrationStatus.INCOMPLETE.name(), org.assertj.core.api.Assertions.from(RegistrationStatus.class));
        });

        Page<?> second = dataElementService.list(null, List.of(RegistrationStatus.INCOMPLETE), PageRequest.of(1, 2));
        assertThat(second.getTotalElements()).isEqualTo(3);
        assertThat(second.getContent()).hasSize(1);
    }

    @Test
    void dataElement_list_multiStatusAndKeyword_combinesWithUnionAndKeywordAnd() {
        Page<io.github.matrixlane.metadataregistry.web.dto.dataelement.DataElementResponse> union =
                dataElementService.list(null, List.of(RegistrationStatus.INCOMPLETE, RegistrationStatus.RECORDED), PageRequest.of(0, 50));
        assertThat(union.getTotalElements()).isEqualTo(5);
        assertThat(union.getContent()).allSatisfy(r ->
                assertThat(r.meta().registrationStatus()).isIn("INCOMPLETE", "RECORDED"));

        Page<io.github.matrixlane.metadataregistry.web.dto.dataelement.DataElementResponse> withKeyword =
                dataElementService.list("Alpha", List.of(RegistrationStatus.INCOMPLETE), PageRequest.of(0, 50));
        assertThat(withKeyword.getTotalElements()).isEqualTo(2);
        assertThat(withKeyword.getContent()).extracting(r -> r.meta().identifier())
                .containsExactlyInAnyOrder("DE-FLT-INC-1", "DE-FLT-INC-2");
    }

    @Test
    void list_withoutStatus_keepsUnmanagedRowsVisible() {
        long all = dataElementRepository.count();
        Page<io.github.matrixlane.metadataregistry.web.dto.dataelement.DataElementResponse> page =
                dataElementService.list(null, PageRequest.of(0, 50));
        assertThat(page.getTotalElements()).isEqualTo(all);
        assertThat(page.getContent()).anySatisfy(r ->
                assertThat(r.meta().identifier()).isEqualTo("DE-FLT-NONE-1"));
    }

    @Test
    void valueDomain_and_conceptualDomain_byType_supportCommaSeparatedValues() {
        ValueDomain vdDesc = new DescribedValueDomain();
        vdDesc.setDataType(stringType);
        designate(vdDesc, "TypeFilterDescVd");
        identify(vdDesc, "VD-TF-DES", RegistrationStatus.RECORDED);
        valueDomainRepository.save(vdDesc);

        Page<io.github.matrixlane.metadataregistry.web.dto.valuedomain.ValueDomainResponse> multiVd =
                valueDomainService.list(null, "DESCRIBED,LOCAL_ENUMERATED", List.of(RegistrationStatus.RECORDED), PageRequest.of(0, 50));
        assertThat(multiVd.getContent()).anySatisfy(r -> assertThat(r.type()).isEqualTo("DESCRIBED"));
        assertThat(multiVd.getContent()).allSatisfy(r -> assertThat(r.type()).isIn("DESCRIBED", "LOCAL_ENUMERATED"));

        var cdMulti = conceptualDomainService.list(null, "DESCRIBED,LOCAL_ENUMERATED", List.of(RegistrationStatus.INCOMPLETE), PageRequest.of(0, 50));
        assertThat(cdMulti.getTotalElements()).isEqualTo(2);
        assertThat(cdMulti.getContent()).allSatisfy(r -> assertThat(r.type()).isIn("DESCRIBED", "LOCAL_ENUMERATED"));
        assertThat(cdMulti.getContent()).allSatisfy(r -> assertThat(r.meta().registrationStatus()).isEqualTo("INCOMPLETE"));

        var cdEnumeratedCompat = conceptualDomainService.list(null, "ENUMERATED", List.of(), PageRequest.of(0, 50));
        assertThat(cdEnumeratedCompat.getContent()).allSatisfy(r -> assertThat(r.type()).isNotEqualTo("DESCRIBED"));
        assertThat(cdEnumeratedCompat.getContent()).anySatisfy(r -> assertThat(r.type()).isEqualTo("LOCAL_ENUMERATED"));
    }

    @Test
    void httpEndpoints_allElevenAcceptStatusAndFilterContentAndTotal() throws Exception {
        String[] bases = {
                "/api/v1/conceptual-domains", "/api/v1/value-domains", "/api/v1/data-elements",
                "/api/v1/data-element-concepts", "/api/v1/object-classes", "/api/v1/properties",
                "/api/v1/data-types", "/api/v1/data-type-schemes", "/api/v1/value-meanings",
                "/api/v1/contexts", "/api/v1/naming-conventions"
        };
        for (String base : bases) {
            MvcResult allResult = mockMvc.perform(get(base).param("size", "500"))
                    .andExpect(status().isOk())
                    .andReturn();
            com.fasterxml.jackson.databind.JsonNode allJson = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(allResult.getResponse().getContentAsString()).get("data");
            long expectedInc = 0;
            for (var node : allJson.get("content")) {
                var meta = node.get("meta");
                if (meta != null && !meta.isNull() && "INCOMPLETE".equals(meta.path("registrationStatus").asText())) {
                    expectedInc++;
                }
            }

            MvcResult incResult = mockMvc.perform(get(base).param("status", "INCOMPLETE").param("size", "500"))
                    .andExpect(status().isOk())
                    .andReturn();
            com.fasterxml.jackson.databind.JsonNode incJson = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(incResult.getResponse().getContentAsString()).get("data");
            assertThat(incJson.get("totalElements").asLong()).as("%s totalElements", base).isEqualTo(expectedInc);
            for (var node : incJson.get("content")) {
                assertThat(node.get("meta").path("registrationStatus").asText()).as(base).isEqualTo("INCOMPLETE");
            }
        }
    }

    @Test
    void httpEndpoints_invalidStatus_returns400BadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/data-elements").param("status", "INCOMPLETE,BOGUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ApiCodes.BAD_REQUEST));
        mockMvc.perform(get("/api/v1/conceptual-domains").param("status", "NOT_A_STATUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ApiCodes.BAD_REQUEST));
    }

    private DataElement newDataElement(String identifier, String name, RegistrationStatus status) {
        DataElement de = new DataElement();
        designate(de, name);
        identify(de, identifier, status);
        return de;
    }

    private DataElement newUnmanagedDataElement(String identifier, String name) {
        DataElement de = new DataElement();
        designate(de, name);
        return de;
    }

    private ConceptualDomain newConceptualDomain(String identifier, String name, RegistrationStatus status, boolean localEnum) {
        ConceptualDomain cd = localEnum ? new LocalEnumeratedConceptualDomain() : new DescribedConceptualDomain();
        designate(cd, name);
        identify(cd, identifier, status);
        return cd;
    }

    private void designate(Item item, String name) {
        Designation designation = new Designation();
        designation.setSign(Sign.of(name));
        designation.setItem(item);
        item.getDesignations().add(designation);
    }

    private void identify(Item item, String identifier, RegistrationStatus status) {
        AdministeredItem ai = new AdministeredItem(item);
        ai.setCreationDateTime(LocalDateTime.now());
        ai.setLastChangeDateTime(LocalDateTime.now());
        if (status != null) {
            RegistrationState state = new RegistrationState();
            state.setRegistrationStatus(status);
            state.setEffectiveDate(LocalDateTime.now());
            ai.setRegistrationState(state);
        }
        item.setIdentifiedItem(ai);
        ScopedIdentifier si = new ScopedIdentifier(identifier, null, ai);
        si.setVersion("1.0.0");
        ai.getScopedIdentifiers().add(si);
    }
}
```

注：上面 `dataElement_list_singleStatus_...` 中第一段 `Object meta = ...` 写得繁琐，落盘时直接写简洁版（实现代码同等、测试更干净）：

```java
        Page<io.github.matrixlane.metadataregistry.web.dto.dataelement.DataElementResponse> first =
                dataElementService.list(null, List.of(RegistrationStatus.INCOMPLETE), PageRequest.of(0, 2));
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.getContent()).hasSize(2);
        assertThat(first.getContent()).allSatisfy(r ->
                assertThat(r.meta().registrationStatus()).isEqualTo("INCOMPLETE"));
```

检查 `LocalEnumeratedConceptualDomain` 是否位于 `io.github.matrixlane.metadataregistry.dataspecification` 包（已由 `ValueDomain`/`ConceptualDomain` 同包推断，`ConceptualDomainService` 中 `LocalEnumeratedConceptualDomain` 的 import 在落盘前用 Grep 确认并修正 import）。`DataElementResponse.meta()` 返回 `ItemMetaResponse`（含 `registrationStatus()`，前端与 `ItemMetaResponse.java` 均已确认）。`unmanaged` DE 无 `identifiedItem` → `preloadItemMeta` 对 `meta` 返回带 `identifier: null` 或空 meta 对象，`r.meta()` 不为 null 才调 `identifier()`（若 `buildItemMeta` 对无受管链返回 `null`，则 `anySatisfy` 中先做 null 防御或改为通过 `page.getTotalElements() == all` 验证未被误过滤）。

- [ ] **Step 2: 运行集成测试确认 RED**

Run: `mvn -pl metadata-registry-web -am test -Dtest=ItemListStatusFilterIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: 编译失败或测试失败，原因为 `list(String, List<RegistrationStatus>, Pageable)` / `list(String, String, List<RegistrationStatus>, Pageable)` 方法尚不存在。

### Step 2.2 实现 11 个 Service 与 11 个 Controller 及 `byType` 多值

- [ ] **Step 3: 修改 11 个 Service**

对 9 个非 CD/VD 服务（`DataElementService` 实体/响应 `DataElement`/`DataElementResponse`，`DataElementConceptService` 为 `DataElementConcept`/`DataElementConceptResponse`，`ObjectClassService` 为 `ObjectClass`/`ConceptResponse`，`PropertyService` 为 `Property`/`ConceptResponse`，`DataTypeService` 为 `DataType`/`DataTypeResponse`，`DataTypeSchemeService` 为 `DataTypeScheme`/`DataTypeSchemeResponse`，`ValueMeaningService` 为 `ValueMeaning`/`ConceptResponse`，`ContextService` 为 `Context`/`ContextResponse`，`NamingConventionService` 为 `NamingConvention`/`NamingConventionResponse`）：

每个文件补齐 import（若缺）：
```java
import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import java.util.List;
```

原 `list` 替换为（以 `DataElementService` 为例；其余 8 个按各自原有的 `byKeyword` 表达式——`ObjectClassService.byKeyword(keyword)`、`ContextService.byKeyword(keyword)`、`NamingConventionService.byKeyword(keyword)`——与原有的 `preloadItemMeta` / 直接 `map` 返回体原样保留在第二段方法体中）：
```java
    @Transactional(readOnly = true)
    public Page<DataElementResponse> list(String keyword, Pageable pageable) {
        return list(keyword, List.of(), pageable);
    }

    @Transactional(readOnly = true)
    public Page<DataElementResponse> list(String keyword, List<RegistrationStatus> statuses, Pageable pageable) {
        Specification<DataElement> spec = ObjectClassService.byKeyword(keyword);
        Specification<DataElement> statusSpec = ItemListFilters.byRegistrationStatuses(statuses);
        if (statusSpec != null) {
            spec = (spec == null) ? statusSpec : spec.and(statusSpec);
        }
        var page0 = ItemListSorts.findAll(repository, spec, pageable);
        var preload0 = itemAdministrationService.preloadItemMeta(page0.getContent());
        return page0.map(entity -> toResponse(entity, preload0, names));
    }
```
注意：上面最后两行仅示意结构；实际每个文件**保留该方法原有的中间行**（例如 `DataElementService` 原方法还有 `Map<UUID, String> names = itemAdministrationService.preloadPreferredDesignations(collectRelatedIds(page0.getContent()));`，则原样保留 `names` 计算与 `toResponse(entity, preload0, names)` 调用，只在其前插入 `statusSpec` 拼接并改变方法签名、加委托重载）。`ObjectClassService` / `PropertyService` / `ValueMeaningService` / `NamingConventionService` 原为 `return ItemListSorts.findAll(repository, spec, pageable).map(this::toResponse);`，直接在 `ItemListSorts.findAll` 前插入 `statusSpec` 拼接即可。

CD/VD 两个 Service（以 `ConceptualDomainService` 为例，`ValueDomainService` 同构）：
```java
    @Transactional(readOnly = true)
    public Page<ConceptualDomainResponse> list(String keyword, String type, Pageable pageable) {
        return list(keyword, type, List.of(), pageable);
    }

    @Transactional(readOnly = true)
    public Page<ConceptualDomainResponse> list(String keyword, String type,
                                               List<RegistrationStatus> statuses, Pageable pageable) {
        Specification<ConceptualDomain> spec = ObjectClassService.byKeyword(keyword);
        Specification<ConceptualDomain> typeSpec = byType(type);
        if (typeSpec != null) {
            spec = (spec == null) ? typeSpec : spec.and(typeSpec);
        }
        Specification<ConceptualDomain> statusSpec = ItemListFilters.byRegistrationStatuses(statuses);
        if (statusSpec != null) {
            spec = (spec == null) ? statusSpec : spec.and(statusSpec);
        }
        var page0 = ItemListSorts.findAll(repository, spec, pageable);
        var preload0 = itemAdministrationService.preloadItemMeta(page0.getContent());
        return page0.map(entity -> toResponse(entity, preload0));
    }
```
（`ValueDomainService` 新重载体内保留原有 `names` 预取与 `toResponse(entity, preload0, names, true)` 调用。）

`ConceptualDomainService.byType` 与 `ValueDomainService.byType` 分别改为（CD 版，`bySingleType` 的 switch 分支逐字复制原 `byType` switch 四个分支）：
```java
    public static Specification<ConceptualDomain> byType(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        List<Specification<ConceptualDomain>> specs = new ArrayList<>();
        for (String token : type.split(",")) {
            Specification<ConceptualDomain> single = bySingleType(token);
            if (single != null) {
                specs.add(single);
            }
        }
        if (specs.isEmpty()) {
            return null;
        }
        Specification<ConceptualDomain> combined = specs.get(0);
        for (int i = 1; i < specs.size(); i++) {
            combined = combined.or(specs.get(i));
        }
        return combined;
    }

    private static Specification<ConceptualDomain> bySingleType(String type) {
        String normalized = type.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "DESCRIBED" -> (root, query, cb) -> cb.equal(root.type(), DescribedConceptualDomain.class);
            case "LOCAL_ENUMERATED" -> (root, query, cb) -> cb.equal(root.type(), LocalEnumeratedConceptualDomain.class);
            case "REFERENCE_ENUMERATED" -> (root, query, cb) -> cb.equal(root.type(), ReferenceEnumeratedConceptualDomain.class);
            case "ENUMERATED" -> (root, query, cb) -> root.type().in(LocalEnumeratedConceptualDomain.class, ReferenceEnumeratedConceptualDomain.class);
            default -> null;
        };
    }
```
`ValueDomainService` 用 `ValueDomain` / `ValueDomainType` 对应的 `DescribedValueDomain`、`LocalEnumeratedValueDomain`、`ReferenceEnumeratedValueDomain`（该类原有 import 保持不变），确认 `ArrayList` 已 import（VD `byType` 原文件已 import `java.util.List`，补 `import java.util.ArrayList;`）。

- [ ] **Step 4: 修改 11 个 Controller**

9 个非 CD/VD Controller 原 `list`：
```java
    public ApiResponse<PageResponse<DataElementResponse>> list(@RequestParam(required = false) String q,
                                                               Pageable pageable) {
        return ApiResponse.ok(PageResponse.of(service.list(q, pageable)));
    }
```
改为（`@Operation(summary = ...)` 保持原样，方法参数对齐各文件既有缩进即可）：
```java
    public ApiResponse<PageResponse<DataElementResponse>> list(@RequestParam(required = false) String q,
                                                               @RequestParam(required = false) String status,
                                                               Pageable pageable) {
        List<RegistrationStatus> statuses = ItemListFilters.parseRegistrationStatuses(status);
        if (statuses.isEmpty()) {
            return ApiResponse.ok(PageResponse.of(service.list(q, pageable)));
        }
        return ApiResponse.ok(PageResponse.of(service.list(q, statuses, pageable)));
    }
```
`ContextController.list` 与 `NamingConventionController.list` 原签名是多行参数形式（`@RequestParam(required = false) String q,\n Pageable pageable`），按各自现有格式精确替换方法体部分。`ValueMeaningController` 响应类型为 `ConceptResponse`，其余按各自响应类型。

各 Controller 补齐缺失的 import（已读源码确认 11 个 Controller 当前都只 import `java.util.UUID` 而未 import `java.util.List` 的，统一补 `import java.util.List;`；均补下面三个类 import）：
```java
import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import io.github.matrixlane.metadataregistry.web.service.ItemListFilters;
import java.util.List;
```
（`java.util.List` 按各文件 import 排序风格放在 `java.util.UUID` 之前；避免重复 import。）

CD/VD Controller（以 `ConceptualDomainController` 为例，`ValueDomainController` 把类型换为 `ValueDomainResponse`）：
```java
    @GetMapping
    @Operation(summary = "分页列出概念域",
            description = "可选 type 过滤：DESCRIBED / LOCAL_ENUMERATED / REFERENCE_ENUMERATED / ENUMERATED（=Local+Reference 任一）；可选 status 过滤（支持逗号分隔多状态）")
    public ApiResponse<PageResponse<ConceptualDomainResponse>> list(@RequestParam(required = false) String q,
                                                                    @RequestParam(required = false) String type,
                                                                    @RequestParam(required = false) String status,
                                                                    Pageable pageable) {
        List<RegistrationStatus> statuses = ItemListFilters.parseRegistrationStatuses(status);
        if (statuses.isEmpty()) {
            return ApiResponse.ok(PageResponse.of(service.list(q, type, pageable)));
        }
        return ApiResponse.ok(PageResponse.of(service.list(q, type, statuses, pageable)));
    }
```

- [ ] **Step 5: 运行新集成测试与 `ItemListFiltersTest` 确认 GREEN**

Run: `mvn -pl metadata-registry-web -am test -Dtest=ItemListFiltersTest,ItemListStatusFilterIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: BUILD SUCCESS，全部测试通过（11 个端点过滤 `totalElements` 精确、非法状态 400、`type` 多值与兼容通过）。

- [ ] **Step 6: 运行既有相关测试确认零回归**

Run: `mvn -pl metadata-registry-web -am test -Dtest=ItemKeywordIdentifierSearchIntegrationTest,NamingConventionControllerTest,NamingConventionServiceTest,ContextControllerTest,AdministeredItemControllerTest,AdministeredItemServiceTest -Dsurefire.failIfNoSpecifiedTests=false`（若某个类名不存在导致空匹配，去掉该类名重跑并记录实际列表）
Expected: BUILD SUCCESS，全部通过。

---

## Task 3: 前端 `DataTablePage` 远程筛选机制（红 → 绿）

**Files:**
- Modify: `metadata-registry-ui/src/components/DataTablePage.spec.ts`
- Modify: `metadata-registry-ui/src/components/DataTablePage.vue`
- Modify: `metadata-registry-ui/src/types/common.ts`

**Interfaces:**
- Consumes: 各页传入 `:fetch-fn`。
- Produces: `DataTablePage` 支持列 `filters` + `column-key` 远程筛选；`filter-change` 向父组件 emit `Record<string, string>`（仅非空筛选的逗号拼接值）；`PageQuery` 增加 `type?: string`。

- [ ] **Step 1: 在 `DataTablePage.spec.ts` 追加失败测试**

新增 describe 块（注意现有 `PAGE` 常量和 `mountTable` 工具函数可复用）：

```typescript
describe('DataTablePage 远程表头枚举筛选', () => {
  it('filter-change 将单选与多选值按 column-key 逗号拼接并回到第 1 页请求', async () => {
    const fetchFn = vi.fn().mockResolvedValue(PAGE);
    const wrapper = mountTable(
      { fetchFn },
      {
        columns: `
          <el-table-column prop="meta.registrationStatus" column-key="status" label="状态" :filters="[{ text: '不完整', value: 'INCOMPLETE' }, { text: '已记录', value: 'RECORDED' }]" />
          <el-table-column prop="type" column-key="type" label="类型" :filters="[{ text: '描述型', value: 'DESCRIBED' }, { text: '本地枚举型', value: 'LOCAL_ENUMERATED' }]" />
        `,
      }
    );
    await flushPromises();
    expect(fetchFn).toHaveBeenLastCalledWith(expect.objectContaining({ page: 0 }));

    wrapper.findComponent(ElTable).vm.$emit('filter-change', {
      status: ['INCOMPLETE', 'RECORDED'],
      type: ['LOCAL_ENUMERATED'],
    });
    await flushPromises();

    const lastParams = fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>;
    expect(lastParams.status).toBe('INCOMPLETE,RECORDED');
    expect(lastParams.type).toBe('LOCAL_ENUMERATED');
    expect(lastParams.page).toBe(0);
  });

  it('空数组清空该列筛选参数；多列筛选与关键词、翻页叠加', async () => {
    const fetchFn = vi.fn().mockResolvedValue({ ...PAGE, totalElements: 45 });
    const wrapper = mountTable(
      { fetchFn },
      {
        columns: `<el-table-column prop="meta.registrationStatus" column-key="status" label="状态" :filters="[{ text: '不完整', value: 'INCOMPLETE' }]" />`,
      }
    );
    await flushPromises();

    wrapper.findComponent(ElTable).vm.$emit('filter-change', { status: ['INCOMPLETE'] });
    await flushPromises();
    expect(fetchFn.mock.calls.at(-1)![0]).toMatchObject({ status: 'INCOMPLETE', page: 0 });

    wrapper.findComponent(ElTable).vm.$emit('update:current-page', 3);
    const pagination = wrapper.findComponent({ name: 'ElPagination' });
    pagination.vm.$emit('current-change', 3);
    await flushPromises();
    expect(fetchFn.mock.calls.at(-1)![0]).toMatchObject({ status: 'INCOMPLETE', page: 2 });

    wrapper.findComponent(ElTable).vm.$emit('filter-change', { status: [] });
    await flushPromises();
    expect(fetchFn.mock.calls.at(-1)![0].status).toBeUndefined();
  });

  it('顶部重置清空表头筛选、排序与关键词且只发起一次请求', async () => {
    const fetchFn = vi.fn().mockResolvedValue(PAGE);
    const wrapper = mountTable(
      { fetchFn },
      {
        columns: `<el-table-column prop="meta.registrationStatus" column-key="status" label="状态" :filters="[{ text: '不完整', value: 'INCOMPLETE' }]" sortable />`,
      }
    );
    await flushPromises();

    wrapper.findComponent(ElTable).vm.$emit('filter-change', { status: ['INCOMPLETE'] });
    await flushPromises();
    const callsBeforeReset = fetchFn.mock.calls.length;

    const clearFilterSpy = vi.spyOn(wrapper.findComponent(ElTable).vm, 'clearFilter');
    const resetBtn = wrapper.findAll('button').find((b) => b.text() === '重置');
    expect(resetBtn).toBeTruthy();
    await resetBtn!.trigger('click');
    await flushPromises();

    expect(clearFilterSpy).toHaveBeenCalled();
    expect(fetchFn.mock.calls.length).toBe(callsBeforeReset + 1);
    const lastParams = fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>;
    expect(lastParams.status).toBeUndefined();
    expect(lastParams.q).toBeUndefined();
    expect(lastParams.sort).toBeUndefined();
    expect(lastParams.page).toBe(0);
  });

  it('向父组件抛出 filter-change 事件且不设置 filter-method 进行本地过滤', async () => {
    const wrapper = mountTable(
      {},
      {
        columns: `<el-table-column prop="status" column-key="status" label="状态" :filters="[{ text: '不完整', value: 'INCOMPLETE' }]" />`,
      }
    );
    await flushPromises();
    wrapper.findComponent(ElTable).vm.$emit('filter-change', { status: ['INCOMPLETE'] });
    await flushPromises();
    expect(wrapper.emitted('filter-change')?.at(-1)).toEqual([{ status: 'INCOMPLETE' }]);
  });
});
```

- [ ] **Step 2: 运行 Vitest 确认 RED**

Run（cwd = `metadata-registry-ui`）: `npx vitest run src/components/DataTablePage.spec.ts`
Expected: 新增的「远程表头枚举筛选」describe 用例失败（`status` 未出现在 `fetchFn` 参数中、`filter-change` 未 emit 等）。

- [ ] **Step 3: 修改 `DataTablePage.vue` 与 `types/common.ts`**

`DataTablePage.vue` 模板 `<el-table>` 增加 `@filter-change="handleFilterChange"`：
```html
      <el-table
        ref="tableRef"
        v-loading="loading"
        :data="rows"
        stripe
        row-key="id"
        @sort-change="handleSort"
        @filter-change="handleFilterChange"
        @selection-change="handleSelectionChange"
        class="modern-table"
      >
```

`DataTablePage.vue` script 中 emit 定义增加 `'filter-change'`：
```typescript
const emit = defineEmits<{
  create: [];
  edit: [row: Record<string, unknown>];
  delete: [row: Record<string, unknown>];
  'selection-change': [rows: Record<string, unknown>[]];
  'filter-change': [filters: Record<string, string>];
}>();
```

`query` 声明后新增 `columnFilters`：
```typescript
const columnFilters = reactive<Record<string, string>>({});
```

替换 `fetchData`、`handleReset` 并新增 `handleFilterChange`（`handleSearch`、`handleSort` 保持原样）：
```typescript
async function fetchData() {
  loading.value = true;
  try {
    const res = await props.fetchFn({ ...query, ...columnFilters, page: query.page - 1 });
    rows.value = res.content || [];
    total.value = res.totalElements || 0;
  } finally {
    loading.value = false;
  }
}

function handleFilterChange(filters: Record<string, unknown[]>) {
  for (const [key, values] of Object.entries(filters)) {
    if (Array.isArray(values) && values.length > 0) {
      columnFilters[key] = values.map(String).join(',');
    } else {
      delete columnFilters[key];
    }
  }
  query.page = 1;
  fetchData();
  emit('filter-change', { ...columnFilters });
}
```

`handleReset` 改为：
```typescript
function handleReset() {
  for (const key of Object.keys(columnFilters)) {
    delete columnFilters[key];
  }
  tableRef.value?.clearFilter();
  tableRef.value?.clearSort();
  query.page = 1;
  query.q = undefined;
  query.sort = undefined;
  fetchData();
}
```

`types/common.ts` `PageQuery` 改为：
```typescript
export interface PageQuery {
  page?: number;
  size?: number;
  sort?: string;
  q?: string;
  enabled?: boolean;
  /** 注册状态过滤（注册项/Item 实体列表，支持逗号分隔多状态码） */
  status?: string;
  /** 类型过滤（概念域/值域，支持逗号分隔多类型码） */
  type?: string;
  /** 关键词搜索（参考文档选择器远程搜索用） */
  keyword?: string;
}
```

- [ ] **Step 4: 运行 Vitest 确认 GREEN**

Run（cwd = `metadata-registry-ui`）: `npx vitest run src/components/DataTablePage.spec.ts`
Expected: 全部 PASS（含原批量删除与自定义批量条用例）。

---

## Task 4: 前端共享状态选项常量与 11 个列表页接入（红 → 绿）

**Files:**
- Create: `metadata-registry-ui/src/constants/registrationStatus.ts`
- Create: `metadata-registry-ui/src/views/enumHeaderFilters.spec.ts`
- Modify: 11 个 Vue 列表页。

**Interfaces:**
- Produces:
  - `REGISTRATION_STATUS_VALUES: readonly string[]`（10 个枚举码）
  - `buildRegistrationStatusFilters(t: (key: string) => string): Array<{ text: string; value: string }>`
  - 各列表页在 `DataTablePage` 的 `columns` 插槽内提供带 `column-key`、`filters`（无 `filterMethod`）的 `ElTableColumn`。

- [ ] **Step 1: 写 `enumHeaderFilters.spec.ts` 断言 11 页列配置（先 RED）**

采用真实挂载各页面并检查 `ElTableColumn` 组件 props 的方式（mock 各 api `list`/`get` 返回空分页避免真实请求，mock `useAutoOpenEdit` 避免触发 `useRouter` 上下文依赖）。

完整测试文件要点：

```typescript
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import ElementPlus, { ElTableColumn } from 'element-plus';
import { createI18n } from 'vue-i18n';
import { createRouter, createMemoryHistory } from 'vue-router';
import type { VueWrapper } from '@vue/test-utils';
import zhCN from '@/i18n/zh-CN.json';

vi.mock('@/utils/request', () => ({
  default: { get: vi.fn(), post: vi.fn(), put: vi.fn(), delete: vi.fn() },
  withSilentErrors: vi.fn((fn: () => unknown) => fn()),
}));

vi.mock('@/api/resources', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/api/resources')>();
  const stubCrud = {
    list: vi.fn().mockResolvedValue({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
    get: vi.fn().mockResolvedValue({}),
    create: vi.fn(),
    update: vi.fn(),
    delete: vi.fn().mockResolvedValue(undefined),
  };
  return {
    ...actual,
    conceptualDomainApi: { ...stubCrud },
    valueDomainApi: { ...stubCrud },
    dataElementApi: { ...stubCrud },
    dataElementConceptApi: { ...stubCrud },
    objectClassApi: { ...stubCrud },
    propertyApi: { ...stubCrud },
    dataTypeApi: { ...stubCrud },
    dataTypeSchemeApi: { ...stubCrud },
    valueMeaningApi: { ...stubCrud },
    contextApi: { ...actual.contextApi, list: stubCrud.list, get: stubCrud.get },
    namingConventionApi: { ...actual.namingConventionApi, list: stubCrud.list, get: stubCrud.get },
  };
});

vi.mock('@/composables/useAutoOpenEdit', () => ({ useAutoOpenEdit: vi.fn() }));
vi.mock('@/composables/useRegistryDefaultLanguage', () => ({
  useRegistryDefaultLanguage: () => ({ defaultLanguageId: null }),
}));

const i18n = createI18n({ legacy: false, locale: 'zh-CN', messages: { 'zh-CN': zhCN as any } });
const router = createRouter({ history: createMemoryHistory(), routes: [] });

const mounted: VueWrapper[] = [];
afterEach(() => {
  while (mounted.length) mounted.pop()!.unmount();
  document.body.innerHTML = '';
});
beforeEach(() => vi.clearAllMocks());

async function mountPage(loader: () => Promise<any>) {
  const mod = await loader();
  const wrapper = mount(mod.default, {
    attachTo: document.body,
    global: {
      plugins: [ElementPlus, i18n, router],
      stubs: {
        ItemFormDialog: true,
        ResourceFormDialog: true,
        SmartItemPicker: true,
        ItemAssociationsPanel: true,
        DesignationDefinitionSection: true,
        ContextUsageDialog: true,
      },
    },
  });
  mounted.push(wrapper);
  await flushPromises();
  return wrapper;
}

function columnsOf(wrapper: VueWrapper) {
  return wrapper.findAllComponents(ElTableColumn).map((c) => c.props());
}

const EXPECTED_STATUSES = [
  'INCOMPLETE', 'CANDIDATE', 'RECORDED', 'QUALIFIED', 'STANDARD',
  'PREFERRED_STANDARD', 'SUPERSEDED', 'RETIRED', 'HISTORICAL', 'APPLICATION',
];

describe('11 个 Item 实体列表页枚举列表头筛选配置', () => {
  const statusOnlyPages: Array<[string, () => Promise<any>]> = [
    ['数据元', () => import('./data-element/DataElementList.vue')],
    ['数据元概念', () => import('./data-element-concept/DataElementConceptList.vue')],
    ['对象类', () => import('./object-class/ObjectClassList.vue')],
    ['特性', () => import('./property/PropertyList.vue')],
    ['数据类型', () => import('./data-type/DataTypeList.vue')],
    ['数据类型方案', () => import('./data-type-scheme/DataTypeSchemeList.vue')],
    ['值含义', () => import('./value-meaning/ValueMeaningList.vue')],
    ['上下文', () => import('./context/ContextList.vue')],
    ['命名规范', () => import('./naming-convention/NamingConventionList.vue')],
  ];

  it.each(statusOnlyPages)('%s 状态列提供 column-key=status 的全部状态筛选且无 filterMethod', async (_name, loader) => {
    const cols = columnsOf(await mountPage(loader));
    const statusCol = cols.find((c) => (c as any).columnKey === 'status');
    expect(statusCol, '应存在 column-key="status" 的状态列').toBeTruthy();
    expect(statusCol!.prop).toBe('meta.registrationStatus');
    expect(statusCol!.filterMethod).toBeUndefined();
    expect((statusCol!.filters as any[]).map((f) => f.value)).toEqual(EXPECTED_STATUSES);
    expect((statusCol!.filters as any[]).find((f) => f.value === 'INCOMPLETE')?.text).toBe('不完整');
  });

  it.each([
    ['概念域', () => import('./conceptual-domain/ConceptualDomainList.vue')],
    ['值域', () => import('./value-domain/ValueDomainList.vue')],
  ] as Array<[string, () => Promise<any>]>)('%s 类型列与状态列均支持表头筛选', async (_name, loader) => {
    const cols = columnsOf(await mountPage(loader));
    const typeCol = cols.find((c) => (c as any).columnKey === 'type');
    expect(typeCol).toBeTruthy();
    expect(typeCol!.prop).toBe('type');
    expect(typeCol!.filterMethod).toBeUndefined();
    expect((typeCol!.filters as any[]).map((f) => f.value)).toEqual(['DESCRIBED', 'LOCAL_ENUMERATED', 'REFERENCE_ENUMERATED']);
    expect((typeCol!.filters as any[]).map((f) => f.text)).toEqual(['描述型', '本地枚举型', '引用枚举型']);

    const statusCol = cols.find((c) => (c as any).columnKey === 'status');
    expect(statusCol).toBeTruthy();
    expect((statusCol!.filters as any[]).map((f) => f.value)).toEqual(EXPECTED_STATUSES);
  });
});
```

注意：Vue 模板 kebab-case `column-key` 在 `ElTableColumn` props 上的 camelCase 键为 `columnKey`（`c.props()` 返回声明的 camelCase prop 名；如断言 `c.props().columnKey` 取不到，可改为检查 `c.vm.columnKey` 或 `c.attributes('column-key')`，实现阶段以真实运行输出校准断言方式但不放宽要求）。另外挂载重页面若被 `SmartItemPicker`/`ItemAssociationsPanel` stub 即可避免额外 store 请求；若 `ItemFormDialog` stub 后仍报缺 `provide/inject` 或其他 mock 依赖，给对应子组件加 `shallow: true` 或补齐必要 `@/api/resources` 方法 stub，确保测试运行到列断言。

- [ ] **Step 2: 运行确认 RED**

Run（cwd = `metadata-registry-ui`）: `npx vitest run src/views/enumHeaderFilters.spec.ts`
Expected: 11 组断言失败（尚无任何 `columnKey === 'status'` / `'type'` 列）。

- [ ] **Step 3: 创建 `registrationStatus.ts`**

完整文件：

```typescript
export const REGISTRATION_STATUS_VALUES = [
  'INCOMPLETE', 'CANDIDATE', 'RECORDED', 'QUALIFIED', 'STANDARD',
  'PREFERRED_STANDARD', 'SUPERSEDED', 'RETIRED', 'HISTORICAL', 'APPLICATION',
] as const;

export interface EnumFilterOption {
  text: string;
  value: string;
}

export function buildRegistrationStatusFilters(t: (key: string) => string): EnumFilterOption[] {
  return REGISTRATION_STATUS_VALUES.map((code) => ({
    text: t(`registrationStatus.${code}`),
    value: code,
  }));
}
```

- [ ] **Step 4: 11 个列表页接入列属性与选项常量**

通用状态列模式（9 个已有 `prop="meta.registrationStatus" label="状态"` 的文件——`ConceptualDomainList`、`ValueDomainList`、`DataElementList`、`DataElementConceptList`、`ObjectClassList`、`PropertyList`、`DataTypeList`、`DataTypeSchemeList`、`ValueMeaningList`）：
- 原 `<el-table-column prop="meta.registrationStatus" label="状态" width="120">` 替换为 `<el-table-column prop="meta.registrationStatus" column-key="status" label="状态" width="120" :filters="statusFilters">`（各自 width 值原样保留，均写 `width="120"`，已核对全部为 120）。
- 特殊 2 个：
  - `ContextList.vue`：`<el-table-column label="状态" width="120">` → `<el-table-column prop="meta.registrationStatus" column-key="status" label="状态" width="120" :filters="statusFilters">`
  - `NamingConventionList.vue`：`<el-table-column :label="$t('common.status')" width="140">` → `<el-table-column prop="meta.registrationStatus" column-key="status" :label="$t('common.status')" width="140" :filters="statusFilters">`
- CD/VD 类型列：
  - `ConceptualDomainList.vue`：`<el-table-column prop="type" label="类型" width="140">` → `<el-table-column prop="type" column-key="type" label="类型" width="140" :filters="typeFilters">`
  - `ValueDomainList.vue`：`<el-table-column prop="type" label="值域类型" width="120">` → `<el-table-column prop="type" column-key="type" label="值域类型" width="120" :filters="typeFilters">`
- 各文件 `<script setup lang="ts">`：
  - 若 `import { ref } from 'vue'` 没有 `computed`，改为 `import { computed, ref } from 'vue'`（`ValueDomainList` 已有 `computed`，无需改该行）。
  - 增加 `import { buildRegistrationStatusFilters } from '@/constants/registrationStatus';`（CD/VD 额外无需其它 import）。
  - 在 `tableRef` 声明之前或之后插入：
    - 9 个普通页与特殊 2 页：`const { t } = useI18n(); const statusFilters = computed(() => buildRegistrationStatusFilters(t));` —— 注意各文件可能已有 `useI18n()`（先 Grep 各文件 `useI18n`：已有 `t` 则直接复用现有 `t` 不重复声明；没有则 `import { useI18n } from 'vue-i18n';` 并声明 `const { t } = useI18n();`）。`ConceptualDomainList.vue` 与 `ValueDomainList.vue` 模板用了 `$t` 但 script 是否已调 `useI18n` 需 Grep 确认（未在已读片段看到 `useI18n` import，落盘前逐一 Grep 后决定）。
    - CD/VD `typeFilters`：在 `typeLabel` 函数之后加
      `const typeFilters = computed(() => ['DESCRIBED', 'LOCAL_ENUMERATED', 'REFERENCE_ENUMERATED'].map((code) => ({ text: typeLabel(code), value: code })));`

- [ ] **Step 5: 运行前端测试与构建确认 GREEN**

Run（cwd = `metadata-registry-ui`）:
1. `npx vitest run src/views/enumHeaderFilters.spec.ts src/components/DataTablePage.spec.ts` → 全 PASS
2. `npm test` → 全量 Vitest PASS（若存在与本次无关的既有失败，单独记录并与 HEAD 基线对照）
3. `npm run build` → `vue-tsc --noEmit && vite build` 成功，无 TS 报错

---

## Task 5: 隔离运行实例、Playwright API/UI 冒烟与内置浏览器验证

**Files:**
- Create: `scratch/item-table-enum-header-filter/playwright.config.ts`
- Create: `scratch/item-table-enum-header-filter/api-smoke.spec.ts`
- Create: `scratch/item-table-enum-header-filter/ui-smoke.spec.ts`

**Interfaces:**
- Consumes: 11 个后端 GET 接口的 `status` 参数与前端构建后的页面。
- Produces: 冒烟结果与截图文件（存 `scratch/item-table-enum-header-filter/`），供汇报与代码审查核对。

- [ ] **Step 1: 准备隔离 SQLite 副本库与后端/前端运行环境**

1. 复制本机只读数据源（优先用已就绪预置/活库副本：`C:/Users/matri/.metadata-registry/data/metadata-registry.db` 或 `data/metadata-registry.db`，以 `sqlite3` 或 Java/Python 备份 API 做一致性拷贝）到 `scratch/item-table-enum-header-filter/isolated.db`，记录该副本库中概念域/数据元按状态的真实分布（`INCOMPLETE`、`RECORDED` 等计数）。
2. 用 `mvn -pl metadata-registry-web -am package -DskipTests` 打新 fat jar（先确认 jar 大小正常 ~220MB、非瘦 jar，避免破坏运行中进程：不打 `metadata-registry-web/target` 正在被别人占用的包则加 `-Dproject.build.directory=...`？Maven 不支持命令行直接改 `project.build.directory`，故默认打 `metadata-registry-web/target/*.jar` 前确认无其它 `mvn package` 并发运行，打完后立即复制 jar 到 `scratch/item-table-enum-header-filter/app.jar` 再从副本路径启动）。
3. 启动隔离后端（不覆盖 `application-local.yml` 活库路径，用命令行参数显式指定）：
   - 端口 `18086`（先 `netstat -ano | grep :18086` 确认空闲）；
   - `server.port=18086`、`app.edition=personal`（或与副本库匹配的 profile `personal`）、`spring.datasource.url=jdbc:sqlite:<绝对路径 isolated.db>`、`spring.datasource.driver-class-name=org.sqlite.JDBC`、`spring.flyway.enabled=false`（避免副本库重放迁移；若副本库 schema 版本与代码一致则安全，否则让其正常校验并记录）、`app.mcp.server.enabled=false`（避免占用 8082 与 18001 冲突——属性名先查 `McpProperties` 前缀确认）、`spring.jpa.hibernate.ddl-auto=none`。
   - 用 `curl http://localhost:18086/api/v1/startup/status` 轮询直到 200（并检查响应初始化状态就绪；若副本库被 `InitializationWizardInterceptor` 判未初始化，按副本库实际状态选择已初始化配置启动，目标 `GET /api/v1/conceptual-domains?size=1` 返回 200 且 `code=0`）。
4. 前端隔离服务：在 `metadata-registry-ui` 用 `npx vite --port 15186 --strictPort`，通过环境变量 `VITE_API_BASE=http://localhost:18086/api/v1`（同时确认后端 CORS 允许 `http://localhost:15186`；若有 CORS 限制则改用 Vite 代理——在 `scratch` 写小代理脚本或检查 `vite.config.ts` 现有 proxy 配置，优先复用既有 `/api` 代理指向 `18086`，通过临时 `--mode` 配置或 `vite.config` 环境变量 `VITE_PROXY_TARGET=http://localhost:18086` 实现，不改仓库共享 `vite.config.ts` 默认行为）。

- [ ] **Step 2: 写并运行 Playwright API 冒烟 `api-smoke.spec.ts`**

测试步骤（对 `http://localhost:18086` 请求）：
1. `GET /api/v1/conceptual-domains?size=500&page=0`（若全量 > 500 循环翻页）统计全量中 `meta.registrationStatus === 'INCOMPLETE'` 的真实条数 `incCount`。
2. 若 `incCount > 0`：`GET /api/v1/conceptual-domains?status=INCOMPLETE&size=50` → HTTP 200，每条 `content[i].meta.registrationStatus === 'INCOMPLETE'`，`totalElements === incCount`；若 `incCount === 0` 则记录该环境事实并在隔离副本库通过 API 新建 1 条 `INCOMPLETE` 概念域（走正常 POST `/api/v1/conceptual-domains` 建完整链）后重测使 `incCount >= 1`。
3. 多值过滤：`status=INCOMPLETE,RECORDED` 返回行的状态全部属于二者，`totalElements` 等于全量中两状态数量之和。
4. 类型+状态组合：`type=DESCRIBED,LOCAL_ENUMERATED&status=INCOMPLETE` 每行 `type` 在二者中且状态为 `INCOMPLETE`。
5. 数据元与另一接入页（如对象类）同样验证 `status=INCOMPLETE`。
6. `status=BOGUS` → HTTP 400 且 `code === 400`。
7. 不带 `status` 恢复全量且 `totalElements` 与初始全量一致。

Run: `cd scratch/item-table-enum-header-filter && npx playwright test api-smoke.spec.ts --config=playwright.config.ts`
Expected: 全部 PASS。

- [ ] **Step 3: 写并运行 Playwright UI 冒烟 `ui-smoke.spec.ts`**

场景（指向隔离前端 `http://localhost:15186`）：
1. `page.goto('/conceptual-domains')`，等待表格行加载。
2. 找到表头「状态」单元格 `.el-table__header th` 过滤文本「状态」，点击其中的 `.el-table__column-filter-trigger`。
3. 在弹出浮层 `.el-table-filter__content` 中点击文本「不完整」对应的 `label`（`page.getByLabel('不完整')` 或 `page.locator('.el-table-filter__list-item, .el-checkbox', { hasText: '不完整' }).last()`，按真实 DOM 快照校准选择器），点击「筛选」按钮（`button:has-text("筛选")`）。
4. 断言：
   - 捕获到请求 URL 包含 `status=INCOMPLETE`（`page.waitForRequest` 或 `waitForResponse` 监听 `/conceptual-domains`）；
   - 当前页状态列所有 `.el-tag` 文本均为「不完整」，「名称」表头上方或分页 `.el-pagination__total` 总数等于 API 查出的 `incCount`；
   - 表头筛选触发按钮高亮（`is-active` 类）。
5. 叠加「类型」筛选：选择「描述型」并确认 → 请求带 `type=DESCRIBED` 和 `status=INCOMPLETE`，行类型均为「描述型」、状态均为「不完整」；截图保存 `scratch/item-table-enum-header-filter/ui-filter-combined.png`。
6. 在「类型」筛选浮层点「重置」→ 请求不带 `type` 仍带 `status=INCOMPLETE`。
7. 点击搜索栏「重置」按钮 → 请求不带 `status`/`type`/`sort`，页码为 1，分页总数恢复全量 `totalAll`；截图 `ui-after-reset.png`。

Run: `cd scratch/item-table-enum-header-filter && npx playwright test ui-smoke.spec.ts --config=playwright.config.ts`
Expected: 全部 PASS 且截图落盘可读（用 `Read` 工具读回 PNG 目视确认页面非空白/未报错）。

- [ ] **Step 4: 内置浏览器实际布局与交互验证**

使用 `mcp__desktop_browser__run`（`browser.create_tab` 打开 `http://localhost:15186/conceptual-domains`，必要时 `browser.switch_tab`）：
1. `page.elements.snapshot` / `page.text.snapshot` 获取表头结构与可交互元素 ref。
2. 点击「状态」列表头漏斗按钮 → `page.visual.snapshot` 截图检查筛选浮层位置、复选框文案（含「不完整」）及「筛选/重置」按钮不遮挡不错位。
3. 勾选「不完整」并点「筛选」→ `page.text.snapshot` 验证行状态与分页总数；再叠加「类型」筛选与取消、「重置」恢复，截图 `builtin-browser-conceptual-domain.png` 保存记录（或 `page.visual.snapshot` 返回图直接目视确认）。
4. 抽查 `/data-elements` 状态表头筛选同样生效。
5. 验证完成后关闭隔离标签页，停掉 `18086` 与 `15186` 临时进程并清理临时占用（保留 `scratch/` 内脚本与截图证据）。

---

## Task 6: 规范校验、GitNexus 变更检查、文档同步与代码审查

**Files:**
- Modify: `openspec/changes/item-table-enum-header-filter/tasks.md`（逐项验证后勾选 `- [x]`）
- Modify（仅当内容涉及且确有需要，增量 Edit）: `README.md`、`docs/architecture/ARCHITECTURE.md`
- Modify: `.superpowers-memory/CURRENT_STATE.md`（增量插入本变更条目）
- Create: `.superpowers-memory/session-journal/2026-12-29-item-table-enum-header-filter.md`

- [ ] **Step 1: OpenSpec 与 GitNexus 检查**

1. `openspec validate item-table-enum-header-filter --strict` → 输出 `Change 'item-table-enum-header-filter' is valid`。
2. 由于代码文件有改动，先运行 `node .gitnexus/run.cjs analyze --index-only` 刷新索引，再调用 `mcp__gitnexus__detect_changes`（`scope: "all"`, `repo: "MetadataRegistry"`）→ 确认无 `partial: true` 且无 `truncated: true`（若因并行会话改动触发 `truncated: true`，如实记录并继续针对本变更文件运行局部核对，不谎报干净）。
3. `git status --short` 与逐文件 `git diff` 核对：本变更新增文件仅计划清单内文件；被并行修改过的文件（如 `ConceptualDomainList.vue`、`ValueDomainList.vue` 等）diff 中仍完整保留原有 `useAutoOpenEdit` 等并行改动。清理测试运行产生的多余临时文件（日志/临时 DB 可留在 `scratch/` 或清理关闭后的无用副本，不删除用户既有文件）。

- [ ] **Step 2: 文档同步检查**

- 读 `README.md` 中列表/筛选相关段落，若涉及列表能力清单则增量补充一句表头枚举筛选说明（保留 README 既有未提交改动）；若不涉及则记录无需改动。
- `docs/architecture/ARCHITECTURE.md` 为 GitNexus 生成架构文档，本次仅加只读查询参数与 UI 筛选交互，无模块结构或核心执行流程大幅变化，核对后决定是否保持原样并在汇报说明。

- [ ] **Step 3: 独立代码审查与修复**

- 调用 `Agent`（`subagent_type: "coder"`，只读审查指令，禁止修改文件）评审本变更全部 diff 与 OpenSpec spec/design 对齐度、Element Plus `filter-change`/`clearFilter` 边界、JPA Criteria 子查询类型安全与分页 count、并行改动保护、测试覆盖有效性。要求输出按 BLOCKER / MAJOR / MINOR 分级及精确文件行号证据。
- 对成立的 BLOCKER/MAJOR 用 TDD 修复并重跑对应后端/前端测试与必要的冒烟复测；全部闭环后更新 `tasks.md` 全部任务为 `[x]`。

- [ ] **Step 4: 记忆更新与用户汇报（停在 `continue-archive` 前）**

- 写会话日志并增量更新 `CURRENT_STATE.md`；最终回复汇报：OpenSpec 产物、TDD 红绿证据、回归/构建结果、Playwright API/UI 与内置浏览器实测路径与结果、GitNexus 影响/变更分析结论、审查发现与处置；明确提示「回复 `continue-archive` 后再执行 OpenSpec 归档」，并说明本机 `18001` 运行实例未自动替换（如需部署新包可另行确认）。不执行 `git commit`、不执行 `openspec archive`。


---

## 验证与审查结果记录（2026-12-29 实际执行）

| 验证项 | 测试路径 / 命令 | 实际结果 |
|---|---|---|
| 后端 TDD 单元测试 `ItemListFiltersTest` | `metadata-registry-web/src/test/java/io/github/matrixlane/metadataregistry/web/service/ItemListFiltersTest.java`；`mvnw test -pl metadata-registry-web -am` | 先红（类不存在编译失败 10 处）后绿：**5/5 通过**（`mvn-unit.log`、`mvn-review-it.log`） |
| 后端 SQLite + MockMvc 集成 `ItemListStatusFilterIntegrationTest` | 同目录 `ItemListStatusFilterIntegrationTest.java` | 先红（7 处 `list` 重载不存在编译失败）后绿；评审补强后 **7/7 通过**（连同上项 12/12 `BUILD SUCCESS`，`mvn-review-it.log`）。覆盖全部 11 端点 `0 < expectedInc < totalAll` 非空泛过滤、11 端点逐一非法状态 400、`type+status+q` 三方交集排干扰行、跨页 `totalElements`、无受管链兼容、`type` 多值与 `ENUMERATED` |
| 后端相关既有回归 | `ItemKeywordIdentifierSearchIntegrationTest`、`NamingConventionControllerTest`、`NamingConventionServiceTest`、`ContextControllerTest`、`AdministeredItemControllerTest`、`DataTypeSchemeServiceTest` | **35/35 + 2/2 全部通过**（`mvn-backend-regression.log`），旧 `list` 签名与 Mockito stub 零破坏 |
| 全量后端回归 | `mvnw test -pl metadata-registry-web -am -Dmdr.mcp.port=18386`（仅挪 MCP 端口避开本机 18201 端口占用，日志 `mvn-full-backend-portshift.log`） | 1779 例，10F+4E=14 失败集中在 6 个既有/并行类：`Workspace×9`、`并发锁×2`、`mock×1`（均与项目既有基线记录一致）+ `CommonBaselineGuardTest`/`FreshDatabaseInitializerTest`（并行未提交迁移脚本版本守卫不匹配，本变更未触碰）。本变更新增测试与目标接口测试零失败；`VersionHistory` 6 项默认跑时因端口 18201 被占失败已单独复跑 6/6 通过证实与本变更无关 |
| 前端 TDD | `DataTablePage.spec.ts`、`src/views/enumHeaderFilters.spec.ts` | 先红（4 项筛选断言失败 / 11 页缺 `column-key`）后绿；评审新增乱序覆盖用例先红（`'inc-stale'` 覆盖 `'rec-latest'`）后加 `fetchSeq` 转绿。全量 `npm test` **46 文件 451/451 通过**（`vitest-full-after-review.log`） |
| 前端构建 | `npm run build`（`vue-tsc --noEmit && vite build`） | **通过**（`frontend-build-after-review.log`）；`dist` 已同步 `static` |
| OpenSpec 严格校验 | `openspec validate item-table-enum-header-filter --strict`、`openspec status --change item-table-enum-header-filter --json` | `is valid`，`isPlanningComplete: true`；未使用 OpenSpec apply |
| 隔离环境准备 | `scratch/item-table-enum-header-filter/`（SQLite 在线备份副本库 + 既有闭环链状态种子 + 独立 config/state 指纹 + 独立端口） | 后端 `:18086` `ready:true`、前端 Vite `:15186` 200 就绪；用户 `18001` 全程未重启未写库（验证后 `ready:true`），隔离实例用后已停止并确认端口释放 |
| Playwright API 冒烟 | `scratch/item-table-enum-header-filter/api-smoke.spec.ts` | **3/3 PASS**（评审后复跑 `pw-api-after-review.log`，8.6s） |
| Playwright UI 冒烟 | `scratch/item-table-enum-header-filter/ui-smoke.spec.ts`（真实 Chrome） | **2/2 PASS**（评审后复跑 `pw-ui-after-review.log`，9.9s；含单选/多选/跨列/单列重置/关键词保留多状态交集/顶部重置恰好 1 请求） |
| 内置浏览器实测 | `mcp__desktop_browser__run` 打开 `http://localhost:15186/conceptual-domains` | 表头仅类型/状态有漏斗；浮层布局整齐；勾「不完整」后「筛选」由禁用变可用、结果「共 12 条」全「不完整」；叠加「本地枚举型」得「共 5 条」全为本地枚举型+不完整且两漏斗绿色高亮；顶部「重置」恢复「共 511 条」。截图 `builtin-*.png` |
| GitNexus 影响与变更检查 | 编辑前 `impact`（CRITICAL 已提前告警用户并 Grep 核实；UNKNOWN 已 Grep 核实）+ 最终 `detect_changes(scope="all")` | 最终 `detect_changes` 无 `partial`/`truncated`（`risk_level: critical` 来自全工作区 205 个并行脏文件汇总）；逐文件 `git diff` 与评审确认并行 `useAutoOpenEdit` 等改动完整保留 |
| 独立代码审查 | 只读评审代理首轮 + 复审 | 首轮 `With fixes`（0 Critical、2 Important、5 Minor）→ 修复 Important 1/2 与 Minor 1/3/4/5 并全部重验 → 复审 **Ready to merge: Yes**（0 Critical / 0 Important 遗留；Minor 2 既有分页器行为按范围纪律保留） |


### 追加「数据类型」筛选与现场部署补充验证记录（2026-12-29）

| 验证项 | 测试路径 / 命令 | 实际结果 |
|---|---|---|
| 后端 `dataTypeId` TDD | `ItemListFiltersTest`（`parseDataTypeIds` 3 新用例）、`ItemListStatusFilterIntegrationTest`（`httpValueDomain_dataTypeIdFilter_combinesValidatesAndPaginates`） | 解析单测先红后绿 8/8；HTTP 集成先**运行时红**（`expected 4L but was 6L`）后绿，连同 `ItemKeywordIdentifierSearchIntegrationTest` 共 **25/25 通过**（`mvn-dt-green.log`） |
| 前端 `dataTypeId` TDD 与全量 | `enumHeaderFilters.spec.ts` 新增 3 用例；全量 `npm test` 与 `npm run build` | 3 新用例先红后绿；全量 Vitest **454/454 通过**（`vitest-full-dt.log`），构建**通过**（`frontend-build-dt.log`） |
| 全量后端回归 | `mvnw test -pl metadata-registry-web -am -Dmdr.mcp.port=18386`（`mvn-full-final-dt.log`） | 1784 例，13 失败全部在 5 个既有基线/并行测试类中，**本变更零新增失败** |
| 沙箱 Playwright 与内置浏览器 | `api-smoke.spec.ts`（+`dataTypeId` 项）、`ui-smoke.spec.ts`（+`/value-domains` 数据类型项）于隔离 `:18086`/`:15186` | API **4/4 PASS**、UI **3/3 PASS**；沙箱内置浏览器选 `N 数值型` 实测 **共 146 条**且行内全 `N 数值型`（`builtin-vd-datatype-filtered.png`）。用后沙箱停止、端口释放 |
| 报障根因 | `netstat`/进程命令行 + 直接 curl `18001` 与经 `18101` 代理接口 | 用户浏览 `18101`（Vite 新前端源码）代理到 `18001` **旧 jar**；旧 `18001` 对 `data-elements?status=INCOMPLETE` 实测返回 `total=2212` 全 `STANDARD`（忽略 `status`）。活库真实分布：DE 2212 全 `STANDARD`、CD 1 条 `INCOMPLETE`、VD 709 全 `STANDARD` |
| 受控部署与备份 | 在线热备活库（`integrity_check=ok`）与配置 + 停服后备份旧 jar → `stop.bat` → `package -DskipTests` → `start.bat` | 全部 exit 0；新 fat jar 226,712,413 字节、`Spring-Boot-Version: 3.5.0`、含新后端类与字节级一致的 `dist` 静态首页；新后端 PID `78116` 与 `backend.pid.json` 一致、监督器托管恢复，无关 `18102` 未受影响。备份目录 `scratch/item-table-enum-header-filter/backups/20261229-192727/` |
| 现场 `:18101` 实测 | API 直连/代理检查；Playwright `live-18101.spec.ts`（`SMOKE_BASE_URL=http://localhost:18101`）；内置浏览器 `http://localhost:18101/conceptual-domains` | API 两路一致：DE `INCOMPLETE`=0、DE `STANDARD`=2212、CD `INCOMPLETE`=1、VD `N 数值型`=146、非法 `dataTypeId` 400；现场 Playwright **3/3 PASS**（`pw-live-18101.log`），截图 `live-*.png` 目视核对；内置浏览器筛「不完整」显示 **1 行不完整、共 1 条**（`builtin-live-cd-incomplete-1.png`） |
| 复审与收尾 | 独立评审代理复审追加范围 + 最终 `detect_changes(scope="all")` + `openspec validate --strict` | 复审 **Ready to merge/archive: Yes**（0 Critical / 0 Important）；`detect_changes` 无 `partial`/`truncated`；OpenSpec 严格校验通过，`tasks.md` 全部已勾 |


### 2 秒防抖自动应用补充验证记录（2026-12-29）

| 验证项 | 测试路径 / 结果 |
|---|---|
| 前端防抖 TDD（fake timers） | `DataTablePage.spec.ts` 新增 8 用例：初版 5 项自动应用 RED（`debounce-red3.log`），实现 `DataTablePage.vue` 防抖与 `applyFilterMap` 合并/清理后 **22/22 通过** |
| 全量前端测试与构建 | `vitest-full-debounce.log` **462/462 通过**；`npm run build` 通过（`frontend-build-debounce.log`）；`dist` 已同步源码 `static` |
| jar 直连静态同步与重启 | 重新做热备（`integrity_check=ok`）后 `stop.bat` / `package -DskipTests`（fat jar 与 `dist` 字节一致）/ `start.bat` 全 exit 0；后端 PID `109824` 与 `backend.pid.json` 一致，`18001`/`18101` 均 `ready:true` |
| 真实秒表 Playwright（只读） | `debounce-live.spec.ts` 对 `http://localhost:18101` 与 `http://localhost:18001` **各 3/3 PASS**（`pw-debounce-live-18101.log` / `pw-debounce-live-18001.log`）。实测勾选不点按钮自动触发耗时：`18101` 为 2085ms / 2139ms / 2137ms，`18001` 为 2086ms / 2112ms / 2119ms；覆盖 1.2s 不提前请求、连续变更只发 1 次、手动点筛选 2.6s 内不重复、顶部重置 2.8s 内不复活 |
| 内置浏览器现场实测 | 在 `http://localhost:18101/conceptual-domains` 只勾「不完整」未点「筛选」，自动显示 1 行「不完整」、`共 1 条`，浮层保持打开且勾选态一致；截图 `scratch/item-table-enum-header-filter/builtin-live-debounce-auto-applied.png` 已目视确认，测试标签页已关闭 |
| 独立复审 | 防抖独立复审结论 **Ready? Yes**（0 Critical / 0 Important；假时钟 hook 顺序与逐用例清理已核实无泄漏） |

### 2 秒防抖等待期加载动画补充验证记录（2026-12-29）

| 验证项 | 测试路径 / 结果 |
|---|---|
| 加载反馈 TDD（假时钟 + deferred Promise） | `DataTablePage.spec.ts` 新增 5 用例：RED 日志 `scratch/item-table-enum-header-filter/loading-red.log`（5 项等待期 `loading` 预期 true 实为 false），实现后该文件 **27/27 通过** |
| 全量前端测试与构建 | `vitest-full-loading.log` **467/467 通过**（46 文件）；`npm run build` 通过（`frontend-build-loading.log`）；`dist` 已同步源码 `static` |
| jar 直连静态同步与重启 | 热备活库 `backups/20261229-192727/metadata-registry-before-loading.db`（`integrity_check=ok`）→ `stop.bat` / `package -DskipTests` / `start.bat` 全 exit 0，fat jar 内 `index.html` 与 `dist` 字节一致；后端 PID `84768` 与 `backend.pid.json` 一致，`18001`/`18101` 均 `ready:true`，`18086`/`15186` 无残留监听 |
| 真实秒表 Playwright（只读） | `loading-live.spec.ts` 对 `http://localhost:18101` 与 `http://localhost:18001` **各 2/2 PASS**（`pw-loading-18101.log` / `pw-loading-18001.log`）。勾选后遮罩立即可见且提示「2 秒」，1.3s 内零列表请求且总数不变（`共 511 条`），响应后遮罩消退并显示 `共 1 条`；值域 `N 数值型` 请求前 17 个采样点可见遮罩 `min=1` 零闪烁。截图 `live-loading-countdown-cd-18101.png`、`live-loading-countdown-dt-18101.png` 已目视确认 |
| 内置浏览器现场实测 | 在 `http://localhost:18101/value-domains` 只勾 `N 数值型` 未点「筛选」，`page.wait_for`（`共 146 条`）实测 **2109ms** 自动匹配；遮罩正常消退、浮层保持打开可继续勾选，收起浮层后行均为 `N 数值型`。截图 `builtin-live-loading-done-dt-open.png`、`builtin-live-loading-done-dt.png` 已目视确认，测试标签页已关闭 |
| 独立复审与变更检测 | 加载状态机独立复审 **Ready? Yes**（0 Critical / 0 Important）；`analyze --index-only` 后 `detect_changes(scope="all")` 检查 JSON 无 `partial` / `truncated`（`changed_files: 205` 为全工作区并行脏改汇总） |
