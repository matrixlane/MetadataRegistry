package io.github.matrixlane.metadataregistry.web.service;

import io.github.matrixlane.metadataregistry.commonfacilities.basicandcore.core.Item;
import io.github.matrixlane.metadataregistry.commonfacilities.basicandcore.predefinedtypes.Sign;
import io.github.matrixlane.metadataregistry.commonfacilities.designationanddefinition.Designation;
import io.github.matrixlane.metadataregistry.commonfacilities.identification.ScopedIdentifier;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.AdministeredItem;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationState;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import io.github.matrixlane.metadataregistry.dataspecification.DataElement;
import io.github.matrixlane.metadataregistry.web.repository.DataElementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.config.import=",
        "spring.jpa.mapping-resources=orm/orm-sqlite.xml",
        "spring.datasource.url=jdbc:sqlite:file:administered-item-keyword-it?mode=memory&cache=shared",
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
class AdministeredItemKeywordSearchIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private DataElementRepository dataElementRepository;

    @MockBean private SystemSettingService systemSettingService;

    @BeforeEach
    void setUp() {
        when(systemSettingService.isInitialized()).thenReturn(true);
        dataElementRepository.save(newDataElement("VD.STD.GBT2261.1", "性别代码", RegistrationStatus.STANDARD));
        dataElementRepository.save(newDataElement("CD.STD.GBT2261.1", "性别概念域", RegistrationStatus.RECORDED));
        dataElementRepository.save(newDataElement("DE-ID-CARD", "身份证件类型", RegistrationStatus.STANDARD));
    }

    @Test
    void list_byIdentifierKeyword_returnsOnlyMatchingAdministeredItems() throws Exception {
        mockMvc.perform(get("/api/v1/administered-items").param("q", "VD.STD.GBT2261.1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].identifier").value("VD.STD.GBT2261.1"))
                .andExpect(jsonPath("$.data.content[0].itemLabel").value("性别代码"));

        mockMvc.perform(get("/api/v1/administered-items").param("status", "RECORDED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].identifier").value("CD.STD.GBT2261.1"));

        mockMvc.perform(get("/api/v1/administered-items").param("q", "gbt2261"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        mockMvc.perform(get("/api/v1/administered-items")
                        .param("q", "gbt2261")
                        .param("status", "RECORDED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].identifier").value("CD.STD.GBT2261.1"));
    }

    @Test
    void list_byDesignationKeywordAndUnknownKeyword_filtersByName() throws Exception {
        mockMvc.perform(get("/api/v1/administered-items").param("q", "身份证件"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].identifier").value("DE-ID-CARD"))
                .andExpect(jsonPath("$.data.content[0].itemLabel").value("身份证件类型"));

        mockMvc.perform(get("/api/v1/administered-items").param("q", "NO-SUCH-KEYWORD-999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0))
                .andExpect(jsonPath("$.data.content").isEmpty());
    }

    private DataElement newDataElement(String identifier, String name, RegistrationStatus status) {
        DataElement de = new DataElement();
        Designation designation = new Designation();
        designation.setSign(Sign.of(name));
        designation.setItem(de);
        de.getDesignations().add(designation);

        AdministeredItem ai = new AdministeredItem((Item) de);
        ai.setCreationDateTime(LocalDateTime.now());
        ai.setLastChangeDateTime(LocalDateTime.now());
        RegistrationState state = new RegistrationState();
        state.setRegistrationStatus(status);
        state.setEffectiveDate(LocalDateTime.now());
        ai.setRegistrationState(state);
        de.setIdentifiedItem(ai);
        ScopedIdentifier si = new ScopedIdentifier(identifier, null, ai);
        si.setVersion("1.0.0");
        ai.getScopedIdentifiers().add(si);
        return de;
    }
}
