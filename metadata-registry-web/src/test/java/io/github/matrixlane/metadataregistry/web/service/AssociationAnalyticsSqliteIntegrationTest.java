package io.github.matrixlane.metadataregistry.web.service;

import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import io.github.matrixlane.metadataregistry.web.common.BusinessException;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationCoverageSummary;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationLinkRow;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationQueryMode;
import io.github.matrixlane.metadataregistry.web.dto.association.CdConsistencyStatus;
import io.github.matrixlane.metadataregistry.web.dto.association.ItemAssociationsSummary;
import io.github.matrixlane.metadataregistry.web.dto.association.StandardAssociationType;
import io.github.matrixlane.metadataregistry.web.service.database.DatabaseEnvironment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link AssociationAnalyticsService} 真实 SQLite 集成测试（add-mcp-association-analytics）。
 */
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.jpa.mapping-resources=orm/orm-sqlite.xml",
        "spring.datasource.url=jdbc:sqlite:file:./target/assoc-analytics-it-test.db",
        "spring.datasource.driver-class-name=org.sqlite.JDBC",
        "spring.datasource.username=",
        "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.community.dialect.SQLiteDialect",
        "spring.jpa.properties.hibernate.default_schema=main",
        "app.seed.demo-data.enabled=false",
        "mdr.mcp.enabled=false"
})
@ActiveProfiles("test")
@Transactional
class AssociationAnalyticsSqliteIntegrationTest {

    @Autowired
    private AssociationAnalyticsService analyticsService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DatabaseEnvironment env;

    private UUID dtId;
    private UUID cd1ItemId;
    private UUID cd2ItemId;
    private UUID decLinkedItemId;
    private UUID decUnlinkedItemId;
    private UUID vd1ItemId;
    private UUID vd1AdminId;
    private UUID vd2ItemId;
    private UUID deConsistentItemId;
    private UUID deMismatchItemId;
    private UUID deUnlinkedItemId;

    private String t(String table) {
        return env.qualifyAuto(table);
    }

    @BeforeEach
    void seedData() {
        dtId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO " + t("item") + " (id) VALUES (?)", env.toJdbcUuid(dtId));
        jdbcTemplate.update("INSERT INTO " + t("data_type") + " (id, annotation) VALUES (?, ?)",
                env.toJdbcUuid(dtId), "Text");

        cd1ItemId = seedAdministered("CD-01", "概念域一", RegistrationStatus.RECORDED);
        insertConceptualDomain(cd1ItemId);
        cd2ItemId = seedAdministered("CD-02", "概念域二", RegistrationStatus.RECORDED);
        insertConceptualDomain(cd2ItemId);

        decLinkedItemId = seedAdministered("DEC-01", "已关联概念", RegistrationStatus.RECORDED);
        insertDec(decLinkedItemId);
        decUnlinkedItemId = seedAdministered("DEC-02", "未关联概念", RegistrationStatus.INCOMPLETE);
        insertDec(decUnlinkedItemId);

        // DEC-01 <-> CD-01
        jdbcTemplate.update("INSERT INTO " + t("data_element_concept_domain")
                        + " (conceptual_domain_id, data_element_concept_id) VALUES (?, ?)",
                env.toJdbcUuid(cd1ItemId), env.toJdbcUuid(decLinkedItemId));

        // VD-01 -> CD-01; VD-02 -> CD-02
        vd1ItemId = seedAdministered("VD-01", "值域一", RegistrationStatus.RECORDED);
        vd1AdminId = findAdminIdByItemId(vd1ItemId);
        insertValueDomain(vd1ItemId, cd1ItemId);

        vd2ItemId = seedAdministered("VD-02", "值域二", RegistrationStatus.RECORDED);
        insertValueDomain(vd2ItemId, cd2ItemId);

        // DE-01: DEC-01 + VD-01 => CONSISTENT (both CD-01)
        deConsistentItemId = seedAdministered("DE-01", "一致数据元", RegistrationStatus.RECORDED);
        insertDataElement(deConsistentItemId, decLinkedItemId, vd1ItemId);

        // DE-02: DEC-01 (CD-01) + VD-02 (CD-02) => MISMATCH
        deMismatchItemId = seedAdministered("DE-02", "冲突数据元", RegistrationStatus.RECORDED);
        insertDataElement(deMismatchItemId, decLinkedItemId, vd2ItemId);

        // DE-03: no DEC, no VD => UNLINKED & INCOMPLETE_CHAIN
        deUnlinkedItemId = seedAdministered("DE-03", "未关联数据元", RegistrationStatus.INCOMPLETE);
        insertDataElement(deUnlinkedItemId, null, null);
    }

    @Test
    void getCoverage_shouldComputeAllFourAndGroupByStatus() {
        List<AssociationCoverageSummary> all = analyticsService.getCoverage(
                null, null, null, null, null, true);
        assertThat(all).hasSize(4);

        AssociationCoverageSummary deMeaning = all.stream()
                .filter(s -> s.associationType().equals("data-element-meaning"))
                .findFirst().orElseThrow();
        assertThat(deMeaning.totalCount()).isEqualTo(3);
        assertThat(deMeaning.linkedCount()).isEqualTo(2);
        assertThat(deMeaning.unlinkedCount()).isEqualTo(1);
        assertThat(deMeaning.allLinked()).isFalse();
        assertThat(deMeaning.groups()).hasSize(2);

        AssociationCoverageSummary vdMeaning = all.stream()
                .filter(s -> s.associationType().equals("value-domain-meaning"))
                .findFirst().orElseThrow();
        assertThat(vdMeaning.totalCount()).isEqualTo(2);
        assertThat(vdMeaning.linkedCount()).isEqualTo(2);
        assertThat(vdMeaning.allLinked()).isTrue();
    }

    @Test
    void queryLinks_shouldSupportUnlinkedByTargetAndCdMismatch() {
        Page<AssociationLinkRow> unlinkedDe = analyticsService.queryLinks(
                StandardAssociationType.DATA_ELEMENT_MEANING,
                AssociationQueryMode.UNLINKED,
                null, null, null, null, null, null, null, null,
                PageRequest.of(0, 20));
        assertThat(unlinkedDe.getTotalElements()).isEqualTo(1);
        assertThat(unlinkedDe.getContent().get(0).itemId()).isEqualTo(deUnlinkedItemId);

        // BY_TARGET using administered_item.id of VD-01
        Page<AssociationLinkRow> byVd = analyticsService.queryLinks(
                StandardAssociationType.DATA_ELEMENT_DOMAIN,
                AssociationQueryMode.BY_TARGET,
                null, vd1AdminId, null, null, null, null, null, null,
                PageRequest.of(0, 20));
        assertThat(byVd.getTotalElements()).isEqualTo(1);
        assertThat(byVd.getContent().get(0).itemId()).isEqualTo(deConsistentItemId);

        // CD_MISMATCH default MISMATCH
        Page<AssociationLinkRow> mismatches = analyticsService.queryLinks(
                null, AssociationQueryMode.CD_MISMATCH,
                null, null, "MISMATCH", null, null, null, null, null,
                PageRequest.of(0, 20));
        assertThat(mismatches.getTotalElements()).isEqualTo(1);
        AssociationLinkRow mismatchRow = mismatches.getContent().get(0);
        assertThat(mismatchRow.itemId()).isEqualTo(deMismatchItemId);
        assertThat(mismatchRow.consistencyStatus()).isEqualTo(CdConsistencyStatus.MISMATCH);
        assertThat(mismatchRow.decConceptualDomains()).extracting("itemId").containsExactly(cd1ItemId);
        assertThat(mismatchRow.vdConceptualDomain().itemId()).isEqualTo(cd2ItemId);

        // CD_MISMATCH CONSISTENT
        Page<AssociationLinkRow> consistent = analyticsService.queryLinks(
                null, AssociationQueryMode.CD_MISMATCH,
                null, null, "CONSISTENT", null, null, null, null, null,
                PageRequest.of(0, 20));
        assertThat(consistent.getTotalElements()).isEqualTo(1);
        assertThat(consistent.getContent().get(0).itemId()).isEqualTo(deConsistentItemId);
        assertThat(consistent.getContent().get(0).consistencyStatus()).isEqualTo(CdConsistencyStatus.CONSISTENT);
    }

    @Test
    void getItemAssociations_shouldReturnDirectLinksAndCounts() {
        ItemAssociationsSummary deAssoc = analyticsService.getItemAssociations(deConsistentItemId, "DataElement");
        assertThat(deAssoc).isNotNull();
        assertThat(deAssoc.dataElementConcept().itemId()).isEqualTo(decLinkedItemId);
        assertThat(deAssoc.valueDomain().itemId()).isEqualTo(vd1ItemId);

        ItemAssociationsSummary cdAssoc = analyticsService.getItemAssociations(cd1ItemId, "ConceptualDomain");
        assertThat(cdAssoc).isNotNull();
        assertThat(cdAssoc.referencingValueDomainCount()).isEqualTo(1L);
        assertThat(cdAssoc.referencingDataElementConceptCount()).isEqualTo(1L);

        assertThat(analyticsService.getItemAssociations(UUID.randomUUID(), "ObjectClass")).isNull();
    }

    @Test
    void queryLinks_shouldRejectMissingRequiredParams() {
        assertThatThrownBy(() -> analyticsService.queryLinks(
                StandardAssociationType.DATA_ELEMENT_MEANING,
                AssociationQueryMode.BY_TARGET,
                null, null, null, null, null, null, null, null,
                PageRequest.of(0, 20)))
                .isInstanceOf(BusinessException.class);
    }

    private UUID seedAdministered(String identifier, String label, RegistrationStatus status) {
        UUID itemId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        UUID regStateId = UUID.randomUUID();
        UUID desigId = UUID.randomUUID();
        UUID scopedId = UUID.randomUUID();
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());

        jdbcTemplate.update("INSERT INTO " + t("item") + " (id) VALUES (?)", env.toJdbcUuid(itemId));
        jdbcTemplate.update("INSERT INTO " + t("registered_item") + " (id, item_id) VALUES (?, ?)",
                env.toJdbcUuid(adminId), env.toJdbcUuid(itemId));
        jdbcTemplate.update("INSERT INTO " + t("registration_state")
                        + " (id, registration_status, effective_date) VALUES (?, ?, ?)",
                env.toJdbcUuid(regStateId), status.name(), now);
        jdbcTemplate.update("INSERT INTO " + t("administered_item")
                        + " (id, registration_state_id, creation_date_time) VALUES (?, ?, ?)",
                env.toJdbcUuid(adminId), env.toJdbcUuid(regStateId), now);
        jdbcTemplate.update("INSERT INTO " + t("designation") + " (id, item_id, value) VALUES (?, ?, ?)",
                env.toJdbcUuid(desigId), env.toJdbcUuid(itemId), label);
        jdbcTemplate.update("INSERT INTO " + t("scoped_identifier")
                        + " (id, identified_item_id, identifier, version) VALUES (?, ?, ?, ?)",
                env.toJdbcUuid(scopedId), env.toJdbcUuid(adminId), identifier, "1.0");
        return itemId;
    }

    private UUID findAdminIdByItemId(UUID itemId) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM " + t("registered_item") + " WHERE item_id = ?",
                (rs, rowNum) -> DatabaseEnvironment.toUuid(rs.getObject("id")),
                env.toJdbcUuid(itemId));
    }

    private void insertConceptualDomain(UUID itemId) {
        jdbcTemplate.update("INSERT INTO " + t("concept") + " (id) VALUES (?)", env.toJdbcUuid(itemId));
        jdbcTemplate.update("INSERT INTO " + t("conceptual_domain") + " (id) VALUES (?)", env.toJdbcUuid(itemId));
    }

    private void insertDec(UUID itemId) {
        jdbcTemplate.update("INSERT INTO " + t("concept") + " (id) VALUES (?)", env.toJdbcUuid(itemId));
        jdbcTemplate.update("INSERT INTO " + t("data_element_concept") + " (id) VALUES (?)", env.toJdbcUuid(itemId));
    }

    private void insertValueDomain(UUID itemId, UUID cdId) {
        jdbcTemplate.update("INSERT INTO " + t("value_domain")
                        + " (id, data_type_id, conceptual_domain_id) VALUES (?, ?, ?)",
                env.toJdbcUuid(itemId), env.toJdbcUuid(dtId), env.toJdbcUuid(cdId));
    }

    private void insertDataElement(UUID itemId, UUID decId, UUID vdId) {
        jdbcTemplate.update("INSERT INTO " + t("data_element")
                        + " (id, data_element_concept_id, value_domain_id) VALUES (?, ?, ?)",
                env.toJdbcUuid(itemId),
                decId != null ? env.toJdbcUuid(decId) : null,
                vdId != null ? env.toJdbcUuid(vdId) : null);
    }
}
