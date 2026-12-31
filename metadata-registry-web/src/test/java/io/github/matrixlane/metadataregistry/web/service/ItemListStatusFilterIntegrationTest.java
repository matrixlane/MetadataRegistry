package io.github.matrixlane.metadataregistry.web.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.matrixlane.metadataregistry.commonfacilities.basicandcore.core.Context;
import io.github.matrixlane.metadataregistry.commonfacilities.basicandcore.core.Item;
import io.github.matrixlane.metadataregistry.commonfacilities.basicandcore.predefinedtypes.Sign;
import io.github.matrixlane.metadataregistry.commonfacilities.designationanddefinition.Designation;
import io.github.matrixlane.metadataregistry.commonfacilities.designationanddefinition.NamingConvention;
import io.github.matrixlane.metadataregistry.commonfacilities.identification.ScopedIdentifier;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.AdministeredItem;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationState;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import io.github.matrixlane.metadataregistry.dataspecification.ConceptualDomain;
import io.github.matrixlane.metadataregistry.dataspecification.DataElement;
import io.github.matrixlane.metadataregistry.dataspecification.DataElementConcept;
import io.github.matrixlane.metadataregistry.dataspecification.DataType;
import io.github.matrixlane.metadataregistry.dataspecification.DataTypeScheme;
import io.github.matrixlane.metadataregistry.dataspecification.DescribedConceptualDomain;
import io.github.matrixlane.metadataregistry.dataspecification.DescribedValueDomain;
import io.github.matrixlane.metadataregistry.dataspecification.LocalEnumeratedConceptualDomain;
import io.github.matrixlane.metadataregistry.dataspecification.ObjectClass;
import io.github.matrixlane.metadataregistry.dataspecification.Property;
import io.github.matrixlane.metadataregistry.dataspecification.ReferenceEnumeratedConceptualDomain;
import io.github.matrixlane.metadataregistry.dataspecification.ValueDomain;
import io.github.matrixlane.metadataregistry.dataspecification.ValueMeaning;
import io.github.matrixlane.metadataregistry.web.common.ApiCodes;
import io.github.matrixlane.metadataregistry.web.dto.conceptualdomain.ConceptualDomainType;
import io.github.matrixlane.metadataregistry.web.dto.dataelement.DataElementResponse;
import io.github.matrixlane.metadataregistry.web.dto.valuedomain.ValueDomainType;
import io.github.matrixlane.metadataregistry.web.repository.ContextRepository;
import io.github.matrixlane.metadataregistry.web.repository.ConceptualDomainRepository;
import io.github.matrixlane.metadataregistry.web.repository.DataElementConceptRepository;
import io.github.matrixlane.metadataregistry.web.repository.DataElementRepository;
import io.github.matrixlane.metadataregistry.web.repository.DataTypeRepository;
import io.github.matrixlane.metadataregistry.web.repository.DataTypeSchemeRepository;
import io.github.matrixlane.metadataregistry.web.repository.NamingConventionRepository;
import io.github.matrixlane.metadataregistry.web.repository.ObjectClassRepository;
import io.github.matrixlane.metadataregistry.web.repository.PropertyRepository;
import io.github.matrixlane.metadataregistry.web.repository.ValueDomainRepository;
import io.github.matrixlane.metadataregistry.web.repository.ValueMeaningRepository;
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

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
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

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private DataElementRepository dataElementRepository;
    @Autowired private ValueDomainRepository valueDomainRepository;
    @Autowired private ConceptualDomainRepository conceptualDomainRepository;
    @Autowired private DataTypeRepository dataTypeRepository;
    @Autowired private DataElementConceptRepository dataElementConceptRepository;
    @Autowired private ObjectClassRepository objectClassRepository;
    @Autowired private PropertyRepository propertyRepository;
    @Autowired private DataTypeSchemeRepository dataTypeSchemeRepository;
    @Autowired private ValueMeaningRepository valueMeaningRepository;
    @Autowired private ContextRepository contextRepository;
    @Autowired private NamingConventionRepository namingConventionRepository;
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
        dataElementRepository.save(newUnmanagedDataElement("AlphaNoStatus"));

        conceptualDomainRepository.save(newConceptualDomain("CD-FLT-DES-1", "AlphaDescCd", RegistrationStatus.INCOMPLETE, false));
        conceptualDomainRepository.save(newConceptualDomain("CD-FLT-LOC-1", "AlphaLocCd", RegistrationStatus.INCOMPLETE, true));
        conceptualDomainRepository.save(newConceptualDomain("CD-FLT-LOC-2", "BetaLocCd", RegistrationStatus.RECORDED, true));
    }

    @Test
    void dataElement_list_singleStatus_filtersServerSideWithAccurateTotalAcrossPages() {
        Page<DataElementResponse> first =
                dataElementService.list(null, List.of(RegistrationStatus.INCOMPLETE), PageRequest.of(0, 2));
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.getContent()).hasSize(2);
        assertThat(first.getContent()).allSatisfy(r ->
                assertThat(r.meta().registrationStatus()).isEqualTo(RegistrationStatus.INCOMPLETE));

        Page<DataElementResponse> second =
                dataElementService.list(null, List.of(RegistrationStatus.INCOMPLETE), PageRequest.of(1, 2));
        assertThat(second.getTotalElements()).isEqualTo(3);
        assertThat(second.getContent()).hasSize(1);
        assertThat(second.getContent()).allSatisfy(r ->
                assertThat(r.meta().registrationStatus()).isEqualTo(RegistrationStatus.INCOMPLETE));
    }

    @Test
    void dataElement_list_multiStatusAndKeyword_combinesWithUnionAndKeywordAnd() {
        Page<DataElementResponse> union =
                dataElementService.list(null, List.of(RegistrationStatus.INCOMPLETE, RegistrationStatus.RECORDED), PageRequest.of(0, 50));
        assertThat(union.getTotalElements()).isEqualTo(5);
        assertThat(union.getContent()).allSatisfy(r ->
                assertThat(r.meta().registrationStatus()).isIn(RegistrationStatus.INCOMPLETE, RegistrationStatus.RECORDED));

        Page<DataElementResponse> withKeyword =
                dataElementService.list("Alpha", List.of(RegistrationStatus.INCOMPLETE), PageRequest.of(0, 50));
        assertThat(withKeyword.getTotalElements()).isEqualTo(2);
        assertThat(withKeyword.getContent()).allSatisfy(r ->
                assertThat(r.meta().registrationStatus()).isEqualTo(RegistrationStatus.INCOMPLETE));
    }

    @Test
    void list_withoutStatus_keepsUnmanagedRowsVisible() {
        long all = dataElementRepository.count();
        Page<DataElementResponse> page = dataElementService.list(null, PageRequest.of(0, 50));
        assertThat(page.getTotalElements()).isEqualTo(all);
        assertThat(page.getContent()).anySatisfy(r -> assertThat(r.label()).isEqualTo("AlphaNoStatus"));
    }

    @Test
    void valueDomain_and_conceptualDomain_byType_supportCommaSeparatedValuesAndStatus() {
        ValueDomain vdDesc = new DescribedValueDomain();
        vdDesc.setDataType(stringType);
        designate(vdDesc, "TypeFilterDescVd");
        identify(vdDesc, "VD-TF-DES", RegistrationStatus.RECORDED);
        valueDomainRepository.save(vdDesc);

        var multiVd = valueDomainService.list(null, "DESCRIBED,LOCAL_ENUMERATED",
                List.of(RegistrationStatus.RECORDED), PageRequest.of(0, 50));
        assertThat(multiVd.getContent()).anySatisfy(r -> assertThat(r.type()).isEqualTo(ValueDomainType.DESCRIBED));
        assertThat(multiVd.getContent()).allSatisfy(r ->
                assertThat(r.type()).isIn(ValueDomainType.DESCRIBED, ValueDomainType.LOCAL_ENUMERATED));
        assertThat(multiVd.getContent()).allSatisfy(r ->
                assertThat(r.meta().registrationStatus()).isEqualTo(RegistrationStatus.RECORDED));

        var cdMulti = conceptualDomainService.list(null, "DESCRIBED,LOCAL_ENUMERATED",
                List.of(RegistrationStatus.INCOMPLETE), PageRequest.of(0, 50));
        assertThat(cdMulti.getTotalElements()).isEqualTo(2);
        assertThat(cdMulti.getContent()).allSatisfy(r ->
                assertThat(r.type()).isIn(ConceptualDomainType.DESCRIBED, ConceptualDomainType.LOCAL_ENUMERATED));
        assertThat(cdMulti.getContent()).allSatisfy(r ->
                assertThat(r.meta().registrationStatus()).isEqualTo(RegistrationStatus.INCOMPLETE));

        var cdEnumeratedCompat = conceptualDomainService.list(null, "ENUMERATED", List.of(), PageRequest.of(0, 50));
        assertThat(cdEnumeratedCompat.getContent()).allSatisfy(r -> assertThat(r.type()).isNotEqualTo(ConceptualDomainType.DESCRIBED));
        assertThat(cdEnumeratedCompat.getContent()).anySatisfy(r -> assertThat(r.type()).isEqualTo(ConceptualDomainType.LOCAL_ENUMERATED));
    }

    @Test
    void httpEndpoints_allElevenAcceptStatusAndFilterContentAndTotal() throws Exception {
        seedAllElevenWithMixedStatuses();
        String[] bases = {
                "/api/v1/conceptual-domains", "/api/v1/value-domains", "/api/v1/data-elements",
                "/api/v1/data-element-concepts", "/api/v1/object-classes", "/api/v1/properties",
                "/api/v1/data-types", "/api/v1/data-type-schemes", "/api/v1/value-meanings",
                "/api/v1/contexts", "/api/v1/naming-conventions"
        };
        for (String base : bases) {
            List<JsonNode> allRows = new java.util.ArrayList<>();
            long totalAll = 0;
            int pageNum = 0;
            do {
                MvcResult allResult = mockMvc.perform(get(base).param("size", "200").param("page", String.valueOf(pageNum)))
                        .andExpect(status().isOk())
                        .andReturn();
                JsonNode allJson = MAPPER.readTree(allResult.getResponse().getContentAsString(StandardCharsets.UTF_8)).get("data");
                totalAll = allJson.get("totalElements").asLong();
                allJson.get("content").forEach(allRows::add);
                pageNum++;
            } while (allRows.size() < totalAll && pageNum < 50);

            long expectedInc = 0;
            for (JsonNode node : allRows) {
                JsonNode meta = node.get("meta");
                if (meta != null && !meta.isNull() && "INCOMPLETE".equals(meta.path("registrationStatus").asText())) {
                    expectedInc++;
                }
            }
            assertThat(expectedInc).as("%s expectedInc must be non-vacuous", base).isPositive();
            assertThat(expectedInc).as("%s filtering must narrow totalAll", base).isLessThan(totalAll);

            MvcResult incResult = mockMvc.perform(get(base).param("status", "INCOMPLETE").param("size", "500"))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode incJson = MAPPER.readTree(incResult.getResponse().getContentAsString(StandardCharsets.UTF_8)).get("data");
            assertThat(incJson.get("totalElements").asLong()).as("%s totalElements", base).isEqualTo(expectedInc);
            assertThat(incJson.get("content").size()).as("%s content size", base).isEqualTo(expectedInc);
            for (JsonNode node : incJson.get("content")) {
                assertThat(node.get("meta").path("registrationStatus").asText()).as(base).isEqualTo("INCOMPLETE");
            }

            mockMvc.perform(get(base).param("status", "INCOMPLETE,BOGUS"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(ApiCodes.BAD_REQUEST));
        }

        MvcResult deMulti = mockMvc.perform(get("/api/v1/data-elements")
                        .param("status", "INCOMPLETE,RECORDED").param("size", "500"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode multiJson = MAPPER.readTree(deMulti.getResponse().getContentAsString(StandardCharsets.UTF_8)).get("data");
        assertThat(multiJson.get("totalElements").asLong()).isEqualTo(5);
        for (JsonNode node : multiJson.get("content")) {
            assertThat(node.get("meta").path("registrationStatus").asText()).isIn("INCOMPLETE", "RECORDED");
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

    @Test
    void conceptualDomain_list_threeWayTypeStatusKeywordIntersection_excludesPartialMatches() throws Exception {
        conceptualDomainRepository.save(newConceptualDomainTyped("CD-TRI-INC-D", "TriCondAlphaOne", RegistrationStatus.INCOMPLETE, "DESCRIBED"));
        conceptualDomainRepository.save(newConceptualDomainTyped("CD-TRI-INC-L", "TriCondAlphaTwo", RegistrationStatus.INCOMPLETE, "LOCAL_ENUMERATED"));
        conceptualDomainRepository.save(newConceptualDomainTyped("CD-TRI-REC-D", "TriCondAlphaThree", RegistrationStatus.RECORDED, "DESCRIBED"));
        conceptualDomainRepository.save(newConceptualDomainTyped("CD-TRI-INC-R", "TriCondAlphaFour", RegistrationStatus.INCOMPLETE, "REFERENCE_ENUMERATED"));

        Page<io.github.matrixlane.metadataregistry.web.dto.conceptualdomain.ConceptualDomainResponse> page =
                conceptualDomainService.list("TriCondAlpha", "DESCRIBED,LOCAL_ENUMERATED",
                        List.of(RegistrationStatus.INCOMPLETE), PageRequest.of(0, 20));
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).extracting(r -> r.meta().identifier())
                .containsExactlyInAnyOrder("CD-TRI-INC-D", "CD-TRI-INC-L");

        MvcResult result = mockMvc.perform(get("/api/v1/conceptual-domains")
                        .param("q", "TriCondAlpha")
                        .param("type", "DESCRIBED,LOCAL_ENUMERATED")
                        .param("status", "INCOMPLETE"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).get("data");
        assertThat(data.get("totalElements").asLong()).isEqualTo(2);
        List<String> ids = new java.util.ArrayList<>();
        data.get("content").forEach(n -> ids.add(n.path("meta").path("identifier").asText()));
        assertThat(ids).containsExactlyInAnyOrder("CD-TRI-INC-D", "CD-TRI-INC-L");
    }

    @Test
    void httpValueDomain_dataTypeIdFilter_combinesValidatesAndPaginates() throws Exception {
        DataType dtA = stringType;
        DataType dtB = new DataType();
        designate(dtB, "过滤测试第二类型B");
        dtB = dataTypeRepository.save(dtB);
        DataType dtC = new DataType();
        designate(dtC, "过滤测试第三类型C");
        dtC = dataTypeRepository.save(dtC);

        valueDomainRepository.save(newValueDomainWithType(dtA, "DTF-A-Inc-1", "DTFilter-A-Inc-1", RegistrationStatus.INCOMPLETE));
        valueDomainRepository.save(newValueDomainWithType(dtA, "DTF-A-Inc-2", "DTFilter-A-Inc-2", RegistrationStatus.INCOMPLETE));
        valueDomainRepository.save(newValueDomainWithType(dtA, "DTF-A-Rec", "DTFilter-A-Rec", RegistrationStatus.RECORDED));
        valueDomainRepository.save(newValueDomainWithType(dtB, "DTF-B-Inc", "DTFilter-B-Inc", RegistrationStatus.INCOMPLETE));
        valueDomainRepository.save(newValueDomainWithType(dtC, "DTF-C-Inc", "DTFilter-C-Inc", RegistrationStatus.INCOMPLETE));
        valueDomainRepository.save(newValueDomainWithType(dtA, "DTF-A-NoState", "DTFilter-A-NoState", null));

        String idA = dtA.getId().toString();
        String idB = dtB.getId().toString();
        String idC = dtC.getId().toString();

        JsonNode byTypeOnly = getJson("/api/v1/value-domains", "q", "DTFilter", "dataTypeId", idA);
        assertThat(byTypeOnly.get("totalElements").asLong()).isEqualTo(4);
        assertIds(byTypeOnly, "DTF-A-Inc-1", "DTF-A-Inc-2", "DTF-A-Rec", "DTF-A-NoState");

        JsonNode triple = getJson("/api/v1/value-domains", "q", "DTFilter", "dataTypeId", idA, "status", "INCOMPLETE");
        assertThat(triple.get("totalElements").asLong()).isEqualTo(2);
        assertIds(triple, "DTF-A-Inc-1", "DTF-A-Inc-2");

        JsonNode multiDtStatus = getJson("/api/v1/value-domains", "q", "DTFilter", "dataTypeId", idA + "," + idB, "status", "INCOMPLETE");
        assertThat(multiDtStatus.get("totalElements").asLong()).isEqualTo(3);
        assertIds(multiDtStatus, "DTF-A-Inc-1", "DTF-A-Inc-2", "DTF-B-Inc");

        JsonNode multiDtNoStatus = getJson("/api/v1/value-domains", "q", "DTFilter", "dataTypeId", idA + "," + idB);
        assertThat(multiDtNoStatus.get("totalElements").asLong()).isEqualTo(5);

        JsonNode noDtParam = getJson("/api/v1/value-domains", "q", "DTFilter", "status", "INCOMPLETE");
        assertThat(noDtParam.get("totalElements").asLong()).isEqualTo(4);

        MvcResult p0Res = mockMvc.perform(get("/api/v1/value-domains")
                        .param("q", "DTFilter").param("dataTypeId", idA + "," + idB + "," + idC)
                        .param("status", "INCOMPLETE").param("size", "2").param("page", "0"))
                .andExpect(status().isOk()).andReturn();
        JsonNode p0 = MAPPER.readTree(p0Res.getResponse().getContentAsString(StandardCharsets.UTF_8)).get("data");
        MvcResult p1Res = mockMvc.perform(get("/api/v1/value-domains")
                        .param("q", "DTFilter").param("dataTypeId", idA + "," + idB + "," + idC)
                        .param("status", "INCOMPLETE").param("size", "2").param("page", "1"))
                .andExpect(status().isOk()).andReturn();
        JsonNode p1 = MAPPER.readTree(p1Res.getResponse().getContentAsString(StandardCharsets.UTF_8)).get("data");
        assertThat(p0.get("totalElements").asLong()).isEqualTo(4);
        assertThat(p1.get("totalElements").asLong()).isEqualTo(4);
        assertThat(p0.get("content").size()).isEqualTo(2);
        assertThat(p1.get("content").size()).isEqualTo(2);
        List<String> pageIds = new java.util.ArrayList<>();
        p0.get("content").forEach(n -> pageIds.add(n.path("meta").path("identifier").asText()));
        p1.get("content").forEach(n -> pageIds.add(n.path("meta").path("identifier").asText()));
        assertThat(pageIds).containsExactlyInAnyOrder("DTF-A-Inc-1", "DTF-A-Inc-2", "DTF-B-Inc", "DTF-C-Inc");

        mockMvc.perform(get("/api/v1/value-domains").param("dataTypeId", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ApiCodes.BAD_REQUEST));
        mockMvc.perform(get("/api/v1/value-domains").param("dataTypeId", idA + ",bad-id"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ApiCodes.BAD_REQUEST));
    }

    private JsonNode getJson(String path, String... params) throws Exception {
        var req = get(path);
        for (int i = 0; i < params.length; i += 2) {
            req = req.param(params[i], params[i + 1]);
        }
        MvcResult res = mockMvc.perform(req).andExpect(status().isOk()).andReturn();
        return MAPPER.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8)).get("data");
    }

    private void assertIds(JsonNode data, String... expected) {
        List<String> actual = new java.util.ArrayList<>();
        data.get("content").forEach(n -> actual.add(n.path("meta").path("identifier").asText()));
        assertThat(actual).containsExactlyInAnyOrder(expected);
    }

    private ValueDomain newValueDomainWithType(DataType dataType, String identifier, String name, RegistrationStatus status) {
        ValueDomain vd = new DescribedValueDomain();
        vd.setDataType(dataType);
        designate(vd, name);
        identify(vd, identifier, status);
        return vd;
    }

    private ConceptualDomain newConceptualDomainTyped(String identifier, String name, RegistrationStatus status, String kind) {
        ConceptualDomain cd = switch (kind) {
            case "LOCAL_ENUMERATED" -> new LocalEnumeratedConceptualDomain();
            case "REFERENCE_ENUMERATED" -> new ReferenceEnumeratedConceptualDomain();
            default -> new DescribedConceptualDomain();
        };
        designate(cd, name);
        identify(cd, identifier, status);
        return cd;
    }

    private void seedAllElevenWithMixedStatuses() {
        ValueDomain vdInc = new DescribedValueDomain();
        vdInc.setDataType(stringType);
        seedManagedFixture(vdInc, "SEED-VD-INC", RegistrationStatus.INCOMPLETE);
        valueDomainRepository.save(vdInc);
        ValueDomain vdRec = new DescribedValueDomain();
        vdRec.setDataType(stringType);
        seedManagedFixture(vdRec, "SEED-VD-REC", RegistrationStatus.RECORDED);
        valueDomainRepository.save(vdRec);

        ObjectClass ocInc = new ObjectClass();
        seedManagedFixture(ocInc, "SEED-OC-INC", RegistrationStatus.INCOMPLETE);
        objectClassRepository.save(ocInc);
        ObjectClass ocRec = new ObjectClass();
        seedManagedFixture(ocRec, "SEED-OC-REC", RegistrationStatus.RECORDED);
        objectClassRepository.save(ocRec);

        Property propInc = new Property();
        seedManagedFixture(propInc, "SEED-PROP-INC", RegistrationStatus.INCOMPLETE);
        propertyRepository.save(propInc);
        Property propRec = new Property();
        seedManagedFixture(propRec, "SEED-PROP-REC", RegistrationStatus.RECORDED);
        propertyRepository.save(propRec);

        DataElementConcept decInc = new DataElementConcept();
        decInc.setObjectClass(ocInc);
        decInc.setProperty(propInc);
        seedManagedFixture(decInc, "SEED-DEC-INC", RegistrationStatus.INCOMPLETE);
        dataElementConceptRepository.save(decInc);
        DataElementConcept decRec = new DataElementConcept();
        decRec.setObjectClass(ocRec);
        decRec.setProperty(propRec);
        seedManagedFixture(decRec, "SEED-DEC-REC", RegistrationStatus.RECORDED);
        dataElementConceptRepository.save(decRec);

        DataType dtInc = new DataType();
        seedManagedFixture(dtInc, "SEED-DT-INC", RegistrationStatus.INCOMPLETE);
        dataTypeRepository.save(dtInc);
        DataType dtRec = new DataType();
        seedManagedFixture(dtRec, "SEED-DT-REC", RegistrationStatus.RECORDED);
        dataTypeRepository.save(dtRec);

        DataTypeScheme dtsInc = new DataTypeScheme();
        seedManagedFixture(dtsInc, "SEED-DTS-INC", RegistrationStatus.INCOMPLETE);
        dataTypeSchemeRepository.save(dtsInc);
        DataTypeScheme dtsRec = new DataTypeScheme();
        seedManagedFixture(dtsRec, "SEED-DTS-REC", RegistrationStatus.RECORDED);
        dataTypeSchemeRepository.save(dtsRec);

        ValueMeaning vmInc = new ValueMeaning();
        seedManagedFixture(vmInc, "SEED-VM-INC", RegistrationStatus.INCOMPLETE);
        valueMeaningRepository.save(vmInc);
        ValueMeaning vmRec = new ValueMeaning();
        seedManagedFixture(vmRec, "SEED-VM-REC", RegistrationStatus.RECORDED);
        valueMeaningRepository.save(vmRec);

        Context ctxInc = new Context();
        seedManagedFixture(ctxInc, "SEED-CTX-INC", RegistrationStatus.INCOMPLETE);
        contextRepository.save(ctxInc);
        Context ctxRec = new Context();
        seedManagedFixture(ctxRec, "SEED-CTX-REC", RegistrationStatus.RECORDED);
        contextRepository.save(ctxRec);

        NamingConvention ncInc = new NamingConvention();
        seedManagedFixture(ncInc, "SEED-NC-INC", RegistrationStatus.INCOMPLETE);
        namingConventionRepository.save(ncInc);
        NamingConvention ncRec = new NamingConvention();
        seedManagedFixture(ncRec, "SEED-NC-REC", RegistrationStatus.RECORDED);
        namingConventionRepository.save(ncRec);
    }

    private void seedManagedFixture(Item item, String labelPrefix, RegistrationStatus status) {
        String tag = labelPrefix + "-" + java.util.UUID.randomUUID().toString().substring(0, 8);
        designate(item, tag);
        identify(item, tag, status);
    }

    private DataElement newDataElement(String identifier, String name, RegistrationStatus status) {
        DataElement de = new DataElement();
        designate(de, name);
        identify(de, identifier, status);
        return de;
    }

    private DataElement newUnmanagedDataElement(String name) {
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
