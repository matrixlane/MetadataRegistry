package io.github.matrixlane.metadataregistry.web.service;

import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import io.github.matrixlane.metadataregistry.web.common.ApiCodes;
import io.github.matrixlane.metadataregistry.web.common.BusinessException;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationCoverageGroup;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationCoverageSummary;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationLinkRow;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationQueryMode;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationTargetRef;
import io.github.matrixlane.metadataregistry.web.dto.association.CdConsistencyStatus;
import io.github.matrixlane.metadataregistry.web.dto.association.ItemAssociationsSummary;
import io.github.matrixlane.metadataregistry.web.dto.association.StandardAssociationType;
import io.github.matrixlane.metadataregistry.web.service.database.DatabaseEnvironment;
import io.github.matrixlane.metadataregistry.web.service.database.DatabaseVendor;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 核心四实体（DataElement / DataElementConcept / ConceptualDomain / ValueDomain）
 * 标准关联的覆盖率统计、复杂条件明细钻取与多跳一致性核查服务（add-mcp-association-analytics）。
 *
 * <p>采用原生标量 SQL（{@link JdbcTemplate} + {@link DatabaseEnvironment}）规避 JPA JOINED
 * 继承在 SQLite 下的 64 表 join 上限，并保持与 {@link MetadataSearchService} 一致的受管项口径。</p>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AssociationAnalyticsService {

    private static final Set<String> CORE_TYPES = Set.of(
            "DataElement", "DataElementConcept", "ValueDomain", "ConceptualDomain");

    private final JdbcTemplate jdbcTemplate;
    private final DatabaseEnvironment env;

    private String t(String table) {
        return env.qualifyAuto(table);
    }

    private String firstOne(String column, String table, String condition) {
        if (env.vendor() == DatabaseVendor.SQLSERVER) {
            return "(SELECT TOP 1 " + column + " FROM " + table + " WHERE " + condition + ")";
        }
        return "(SELECT " + column + " FROM " + table + " WHERE " + condition + " LIMIT 1)";
    }

    private String pagingClause() {
        return env.vendor() == DatabaseVendor.SQLSERVER
                ? " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY"
                : " LIMIT ? OFFSET ?";
    }

    /**
     * 统计指定或全部四类核心关联的覆盖率。
     */
    public List<AssociationCoverageSummary> getCoverage(
            StandardAssociationType type,
            RegistrationStatus status,
            UUID registrationAuthorityId,
            UUID namespaceId,
            UUID contextId,
            boolean groupByStatus) {
        List<StandardAssociationType> targets = type != null
                ? List.of(type)
                : List.of(StandardAssociationType.values());
        List<AssociationCoverageSummary> results = new ArrayList<>(targets.size());
        for (StandardAssociationType assocType : targets) {
            results.add(computeCoverage(assocType, status, registrationAuthorityId,
                    namespaceId, contextId, groupByStatus));
        }
        return results;
    }

    private AssociationCoverageSummary computeCoverage(
            StandardAssociationType assocType,
            RegistrationStatus status,
            UUID registrationAuthorityId,
            UUID namespaceId,
            UUID contextId,
            boolean groupByStatus) {
        AssocMeta meta = AssocMeta.of(assocType);
        String linkedCond = linkedConditionSql(assocType);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        appendCommonFilters(where, params, status, registrationAuthorityId, namespaceId, contextId, null);

        String baseFrom = baseSourceFrom(meta.sourceTable());
        String aggSql = "SELECT COUNT(*) AS total_cnt, " +
                "COALESCE(SUM(CASE WHEN " + linkedCond + " THEN 1 ELSE 0 END), 0) AS linked_cnt " +
                baseFrom + where;

        long[] totals = jdbcTemplate.queryForObject(aggSql, (rs, rowNum) -> new long[]{
                rs.getLong("total_cnt"),
                rs.getLong("linked_cnt")
        }, params.toArray());
        long total = totals != null ? totals[0] : 0L;
        long linked = totals != null ? totals[1] : 0L;
        long unlinked = Math.max(0L, total - linked);

        List<AssociationCoverageGroup> groups = List.of();
        if (groupByStatus) {
            String groupSql = "SELECT rs.registration_status AS reg_status, COUNT(*) AS total_cnt, " +
                    "COALESCE(SUM(CASE WHEN " + linkedCond + " THEN 1 ELSE 0 END), 0) AS linked_cnt " +
                    baseFrom + where +
                    " GROUP BY rs.registration_status ORDER BY rs.registration_status";
            groups = jdbcTemplate.query(groupSql, (rs, rowNum) -> {
                String rawStatus = rs.getString("reg_status");
                RegistrationStatus rsEnum = rawStatus != null ? RegistrationStatus.valueOf(rawStatus) : null;
                long gTotal = rs.getLong("total_cnt");
                long gLinked = rs.getLong("linked_cnt");
                long gUnlinked = Math.max(0L, gTotal - gLinked);
                return new AssociationCoverageGroup(
                        rsEnum, gTotal, gLinked, gUnlinked,
                        coverageRate(gTotal, gLinked), gTotal > 0 && gUnlinked == 0);
            }, params.toArray());
        }

        return new AssociationCoverageSummary(
                assocType.pathValue(),
                meta.sourceType(),
                meta.targetType(),
                total,
                linked,
                unlinked,
                coverageRate(total, linked),
                total > 0 && unlinked == 0,
                groups);
    }

    /**
     * 复杂查询与关联明细钻取（支持 ALL / LINKED / UNLINKED / BY_SOURCE / BY_TARGET / CD_MISMATCH）。
     */
    public Page<AssociationLinkRow> queryLinks(
            StandardAssociationType type,
            AssociationQueryMode mode,
            UUID sourceId,
            UUID targetId,
            String consistencyFilter,
            String keyword,
            RegistrationStatus status,
            UUID registrationAuthorityId,
            UUID namespaceId,
            UUID contextId,
            Pageable pageable) {
        AssociationQueryMode effectiveMode = mode != null ? mode : AssociationQueryMode.ALL;
        if (effectiveMode == AssociationQueryMode.CD_MISMATCH) {
            return queryCdConsistency(consistencyFilter, keyword, status,
                    registrationAuthorityId, namespaceId, contextId, pageable);
        }
        if (type == null) {
            throw new BusinessException(ApiCodes.VALIDATION_FAILED,
                    "非 CD_MISMATCH 模式下 associationType 为必填项");
        }
        if (effectiveMode == AssociationQueryMode.BY_SOURCE && sourceId == null) {
            throw new BusinessException(ApiCodes.VALIDATION_FAILED, "BY_SOURCE 模式下 sourceId 为必填项");
        }
        if (effectiveMode == AssociationQueryMode.BY_TARGET && targetId == null) {
            throw new BusinessException(ApiCodes.VALIDATION_FAILED, "BY_TARGET 模式下 targetId 为必填项");
        }

        AssocMeta meta = AssocMeta.of(type);
        String linkedCond = linkedConditionSql(type);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> countParams = new ArrayList<>();
        List<Object> selectParams = new ArrayList<>();

        appendCommonFilters(where, countParams, status, registrationAuthorityId, namespaceId, contextId, keyword);
        appendCommonFilters(new StringBuilder(), selectParams, status, registrationAuthorityId,
                namespaceId, contextId, keyword);

        switch (effectiveMode) {
            case LINKED -> where.append(" AND ").append(linkedCond);
            case UNLINKED -> where.append(" AND NOT (").append(linkedCond).append(")");
            case BY_SOURCE -> {
                where.append(" AND (ai.id = ? OR i.id = ?) ");
                Object jdbcSrc = env.toJdbcUuid(sourceId);
                countParams.add(jdbcSrc);
                countParams.add(jdbcSrc);
                selectParams.add(jdbcSrc);
                selectParams.add(jdbcSrc);
            }
            case BY_TARGET -> {
                appendByTargetFilter(where, countParams, selectParams, type, targetId);
            }
            case ALL -> {
                // no extra mode filter
            }
            default -> throw new IllegalStateException("Unexpected mode: " + effectiveMode);
        }

        String fromClause = baseSourceFrom(meta.sourceTable());
        String countSql = "SELECT COUNT(*) " + fromClause + where;
        Long totalObj = jdbcTemplate.queryForObject(countSql, Long.class, countParams.toArray());
        long total = totalObj != null ? totalObj : 0L;
        if (total == 0L) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        String selectSql = selectSourceColumns(meta.sourceType()) +
                (meta.fkColumn() != null ? ", src." + meta.fkColumn() + " AS fk_target_id " : ", NULL AS fk_target_id ") +
                fromClause + where +
                " ORDER BY ai.creation_date_time DESC, ai.id ASC" +
                pagingClause();
        appendPagingParams(selectParams, pageable);

        List<SourceRowWithFk> rows = jdbcTemplate.query(selectSql,
                (rs, rowNum) -> new SourceRowWithFk(
                        mapTargetRef(rs, meta.sourceType()),
                        DatabaseEnvironment.toUuid(rs.getObject("fk_target_id"))),
                selectParams.toArray());

        Map<UUID, List<AssociationTargetRef>> targetsBySourceItemId =
                loadTargetsForRows(type, meta.targetType(), rows);

        List<AssociationLinkRow> content = rows.stream()
                .map(r -> new AssociationLinkRow(
                        r.source().id(),
                        r.source().itemId(),
                        r.source().itemType(),
                        r.source().itemLabel(),
                        r.source().identifier(),
                        r.source().version(),
                        r.source().registrationStatus(),
                        targetsBySourceItemId.getOrDefault(r.source().itemId(), List.of()),
                        null, null, null, null, null))
                .toList();
        return new PageImpl<>(content, pageable, total);
    }

    private Page<AssociationLinkRow> queryCdConsistency(
            String rawFilter,
            String keyword,
            RegistrationStatus status,
            UUID registrationAuthorityId,
            UUID namespaceId,
            UUID contextId,
            Pageable pageable) {
        String filter = CdConsistencyStatus.parseFilterOrDefault(rawFilter, "MISMATCH");

        String fromClause = baseSourceFrom("data_element") +
                " LEFT JOIN " + t("value_domain") + " vd ON src.value_domain_id = vd.id";
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> countParams = new ArrayList<>();
        List<Object> selectParams = new ArrayList<>();

        appendCommonFilters(where, countParams, status, registrationAuthorityId, namespaceId, contextId, keyword);
        appendCommonFilters(new StringBuilder(), selectParams, status, registrationAuthorityId,
                namespaceId, contextId, keyword);

        String decdTable = t("data_element_concept_domain");
        String hasDecCd = "EXISTS (SELECT 1 FROM " + decdTable +
                " decd WHERE decd.data_element_concept_id = src.data_element_concept_id)";
        String matchDecCd = "EXISTS (SELECT 1 FROM " + decdTable +
                " decd WHERE decd.data_element_concept_id = src.data_element_concept_id" +
                " AND decd.conceptual_domain_id = vd.conceptual_domain_id)";

        switch (filter) {
            case "INCOMPLETE_CHAIN" -> where.append(" AND (src.data_element_concept_id IS NULL OR src.value_domain_id IS NULL " +
                    "OR vd.conceptual_domain_id IS NULL OR NOT ").append(hasDecCd).append(")");
            case "CONSISTENT" -> where.append(" AND src.data_element_concept_id IS NOT NULL AND src.value_domain_id IS NOT NULL " +
                    "AND vd.conceptual_domain_id IS NOT NULL AND ").append(matchDecCd);
            case "MISMATCH" -> where.append(" AND src.data_element_concept_id IS NOT NULL AND src.value_domain_id IS NOT NULL " +
                    "AND vd.conceptual_domain_id IS NOT NULL AND ").append(hasDecCd)
                    .append(" AND NOT ").append(matchDecCd);
            case "ALL" -> {
                // all DataElements
            }
            default -> throw new BusinessException(ApiCodes.VALIDATION_FAILED,
                    "未知的一致性过滤条件 consistencyFilter：" + rawFilter);
        }

        String countSql = "SELECT COUNT(*) " + fromClause + where;
        Long totalObj = jdbcTemplate.queryForObject(countSql, Long.class, countParams.toArray());
        long total = totalObj != null ? totalObj : 0L;
        if (total == 0L) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        String selectSql = selectSourceColumns("DataElement") +
                ", src.data_element_concept_id AS dec_id, " +
                "src.value_domain_id AS vd_id, " +
                "vd.conceptual_domain_id AS vd_cd_id " +
                fromClause + where +
                " ORDER BY ai.creation_date_time DESC, ai.id ASC" +
                pagingClause();
        appendPagingParams(selectParams, pageable);

        List<CdCheckRow> rows = jdbcTemplate.query(selectSql, (rs, rowNum) -> new CdCheckRow(
                mapTargetRef(rs, "DataElement"),
                DatabaseEnvironment.toUuid(rs.getObject("dec_id")),
                DatabaseEnvironment.toUuid(rs.getObject("vd_id")),
                DatabaseEnvironment.toUuid(rs.getObject("vd_cd_id"))), selectParams.toArray());

        List<UUID> decIds = rows.stream().map(CdCheckRow::decId).filter(java.util.Objects::nonNull).distinct().toList();
        Map<UUID, List<UUID>> decToCdIds = loadDecToCdIds(decIds);

        List<UUID> allItemIds = new ArrayList<>();
        for (CdCheckRow row : rows) {
            if (row.decId() != null) allItemIds.add(row.decId());
            if (row.vdId() != null) allItemIds.add(row.vdId());
            if (row.vdCdId() != null) allItemIds.add(row.vdCdId());
            if (row.decId() != null) {
                allItemIds.addAll(decToCdIds.getOrDefault(row.decId(), List.of()));
            }
        }
        Map<UUID, AssociationTargetRef> refsByItemId = loadRefsByItemIds(allItemIds);

        List<AssociationLinkRow> content = rows.stream().map(row -> {
            AssociationTargetRef decRef = row.decId() != null ? refsByItemId.get(row.decId()) : null;
            AssociationTargetRef vdRef = row.vdId() != null ? refsByItemId.get(row.vdId()) : null;
            AssociationTargetRef vdCdRef = row.vdCdId() != null ? refsByItemId.get(row.vdCdId()) : null;
            List<UUID> decCdIdList = row.decId() != null
                    ? decToCdIds.getOrDefault(row.decId(), List.of()) : List.of();
            List<AssociationTargetRef> decCdRefs = decCdIdList.stream()
                    .map(refsByItemId::get)
                    .filter(java.util.Objects::nonNull)
                    .toList();

            CdConsistencyStatus statusVal;
            if (row.decId() == null || row.vdId() == null || row.vdCdId() == null || decCdIdList.isEmpty()) {
                statusVal = CdConsistencyStatus.INCOMPLETE_CHAIN;
            } else if (decCdIdList.contains(row.vdCdId())) {
                statusVal = CdConsistencyStatus.CONSISTENT;
            } else {
                statusVal = CdConsistencyStatus.MISMATCH;
            }

            return new AssociationLinkRow(
                    row.source().id(),
                    row.source().itemId(),
                    row.source().itemType(),
                    row.source().itemLabel(),
                    row.source().identifier(),
                    row.source().version(),
                    row.source().registrationStatus(),
                    null,
                    decRef,
                    vdRef,
                    decCdRefs,
                    vdCdRef,
                    statusVal);
        }).toList();

        return new PageImpl<>(content, pageable, total);
    }

    /**
     * 为 {@code get-item-detail} 查询核心四实体的直接关联摘要；非四类实体返回 null。
     */
    public ItemAssociationsSummary getItemAssociations(UUID itemId, String itemType) {
        if (itemId == null || itemType == null || !CORE_TYPES.contains(itemType)) {
            return null;
        }
        Object jdbcItemId = env.toJdbcUuid(itemId);
        return switch (itemType) {
            case "DataElement" -> {
                List<UUID[]> fks = jdbcTemplate.query(
                        "SELECT data_element_concept_id, value_domain_id FROM " + t("data_element") + " WHERE id = ?",
                        (rs, rowNum) -> new UUID[]{
                                DatabaseEnvironment.toUuid(rs.getObject("data_element_concept_id")),
                                DatabaseEnvironment.toUuid(rs.getObject("value_domain_id"))
                        }, jdbcItemId);
                UUID decId = fks.isEmpty() ? null : fks.get(0)[0];
                UUID vdId = fks.isEmpty() ? null : fks.get(0)[1];
                List<UUID> ids = new ArrayList<>();
                if (decId != null) ids.add(decId);
                if (vdId != null) ids.add(vdId);
                Map<UUID, AssociationTargetRef> refs = loadRefsByItemIds(ids);
                yield new ItemAssociationsSummary(
                        decId != null ? refs.get(decId) : null,
                        vdId != null ? refs.get(vdId) : null,
                        null, null, null, null, null);
            }
            case "ValueDomain" -> {
                List<UUID> cds = jdbcTemplate.query(
                        "SELECT conceptual_domain_id FROM " + t("value_domain") + " WHERE id = ?",
                        (rs, rowNum) -> DatabaseEnvironment.toUuid(rs.getObject("conceptual_domain_id")),
                        jdbcItemId);
                UUID cdId = cds.isEmpty() ? null : cds.get(0);
                Map<UUID, AssociationTargetRef> refs = cdId != null ? loadRefsByItemIds(List.of(cdId)) : Map.of();
                Long deCnt = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM " + t("data_element") + " de " +
                                "JOIN " + t("registered_item") + " ri ON ri.item_id = de.id " +
                                "JOIN " + t("administered_item") + " ai ON ai.id = ri.id " +
                                "WHERE de.value_domain_id = ?",
                        Long.class, jdbcItemId);
                yield new ItemAssociationsSummary(
                        null, null, cdId != null ? refs.get(cdId) : null, null,
                        deCnt != null ? deCnt : 0L, null, null);
            }
            case "DataElementConcept" -> {
                List<UUID> cdIds = jdbcTemplate.query(
                        "SELECT conceptual_domain_id FROM " + t("data_element_concept_domain") +
                                " WHERE data_element_concept_id = ?",
                        (rs, rowNum) -> DatabaseEnvironment.toUuid(rs.getObject("conceptual_domain_id")),
                        jdbcItemId);
                Map<UUID, AssociationTargetRef> refs = loadRefsByItemIds(cdIds);
                List<AssociationTargetRef> cdRefs = cdIds.stream()
                        .map(refs::get)
                        .filter(java.util.Objects::nonNull)
                        .toList();
                Long deCnt = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM " + t("data_element") + " de " +
                                "JOIN " + t("registered_item") + " ri ON ri.item_id = de.id " +
                                "JOIN " + t("administered_item") + " ai ON ai.id = ri.id " +
                                "WHERE de.data_element_concept_id = ?",
                        Long.class, jdbcItemId);
                yield new ItemAssociationsSummary(
                        null, null, null, cdRefs,
                        deCnt != null ? deCnt : 0L, null, null);
            }
            case "ConceptualDomain" -> {
                Long vdCnt = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM " + t("value_domain") + " vd " +
                                "JOIN " + t("registered_item") + " ri ON ri.item_id = vd.id " +
                                "JOIN " + t("administered_item") + " ai ON ai.id = ri.id " +
                                "WHERE vd.conceptual_domain_id = ?",
                        Long.class, jdbcItemId);
                Long decCnt = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM " + t("data_element_concept_domain") + " decd " +
                                "JOIN " + t("registered_item") + " ri ON ri.item_id = decd.data_element_concept_id " +
                                "JOIN " + t("administered_item") + " ai ON ai.id = ri.id " +
                                "WHERE decd.conceptual_domain_id = ?",
                        Long.class, jdbcItemId);
                yield new ItemAssociationsSummary(
                        null, null, null, null, null,
                        vdCnt != null ? vdCnt : 0L,
                        decCnt != null ? decCnt : 0L);
            }
            default -> null;
        };
    }

    private String baseSourceFrom(String sourceTable) {
        return " FROM " + t("administered_item") + " ai " +
                "JOIN " + t("registered_item") + " ii ON ai.id = ii.id " +
                "JOIN " + t("item") + " i ON ii.item_id = i.id " +
                "JOIN " + t(sourceTable) + " src ON src.id = i.id " +
                "LEFT JOIN " + t("registration_state") + " rs ON ai.registration_state_id = rs.id";
    }

    private String selectSourceColumns(String sourceType) {
        return "SELECT ai.id, i.id AS item_id, '" + sourceType + "' AS item_type, " +
                firstOne("d.value", t("designation") + " d", "d.item_id = i.id") + " AS item_label, " +
                firstOne("si.identifier", t("scoped_identifier") + " si", "si.identified_item_id = ai.id") + " AS identifier, " +
                firstOne("si.version", t("scoped_identifier") + " si", "si.identified_item_id = ai.id") + " AS version, " +
                "rs.registration_status ";
    }

    private String linkedConditionSql(StandardAssociationType type) {
        return switch (type) {
            case DATA_ELEMENT_MEANING -> "src.data_element_concept_id IS NOT NULL";
            case DATA_ELEMENT_DOMAIN -> "src.value_domain_id IS NOT NULL";
            case VALUE_DOMAIN_MEANING -> "src.conceptual_domain_id IS NOT NULL";
            case DATA_ELEMENT_CONCEPT_DOMAIN -> "EXISTS (SELECT 1 FROM " + t("data_element_concept_domain") +
                    " rel WHERE rel.data_element_concept_id = src.id)";
        };
    }

    private void appendByTargetFilter(
            StringBuilder where,
            List<Object> countParams,
            List<Object> selectParams,
            StandardAssociationType type,
            UUID targetId) {
        Object jdbcTarget = env.toJdbcUuid(targetId);
        String riTable = t("registered_item");
        if (type == StandardAssociationType.DATA_ELEMENT_CONCEPT_DOMAIN) {
            where.append(" AND EXISTS (SELECT 1 FROM ").append(t("data_element_concept_domain"))
                    .append(" rel WHERE rel.data_element_concept_id = src.id AND (rel.conceptual_domain_id = ? ")
                    .append("OR rel.conceptual_domain_id IN (SELECT tri.item_id FROM ").append(riTable)
                    .append(" tri WHERE tri.id = ?))) ");
        } else {
            String fkCol = AssocMeta.of(type).fkColumn();
            where.append(" AND (src.").append(fkCol).append(" = ? OR src.").append(fkCol)
                    .append(" IN (SELECT tri.item_id FROM ").append(riTable).append(" tri WHERE tri.id = ?)) ");
        }
        countParams.add(jdbcTarget);
        countParams.add(jdbcTarget);
        selectParams.add(jdbcTarget);
        selectParams.add(jdbcTarget);
    }

    private void appendCommonFilters(
            StringBuilder where,
            List<Object> params,
            RegistrationStatus status,
            UUID registrationAuthorityId,
            UUID namespaceId,
            UUID contextId,
            String keyword) {
        if (status != null) {
            where.append(" AND rs.registration_status = ? ");
            params.add(status.name());
        }
        if (registrationAuthorityId != null) {
            where.append(" AND ai.registration_authority_id = ? ");
            params.add(env.toJdbcUuid(registrationAuthorityId));
        }
        if (namespaceId != null) {
            where.append(" AND EXISTS (SELECT 1 FROM ").append(t("scoped_identifier"))
                    .append(" si_ns WHERE si_ns.identified_item_id = ai.id AND si_ns.namespace_id = ?) ");
            params.add(env.toJdbcUuid(namespaceId));
        }
        if (contextId != null) {
            Object jdbcCtx = env.toJdbcUuid(contextId);
            where.append(" AND (EXISTS (SELECT 1 FROM ").append(t("designation")).append(" d_ctx ")
                    .append("JOIN ").append(t("designation_context")).append(" dc ON dc.designation_id = d_ctx.id ")
                    .append("WHERE d_ctx.item_id = i.id AND dc.context_id = ?)")
                    .append(" OR EXISTS (SELECT 1 FROM ").append(t("definition")).append(" df_ctx ")
                    .append("JOIN ").append(t("definition_context")).append(" dfc ON dfc.definition_id = df_ctx.id ")
                    .append("WHERE df_ctx.item_id = i.id AND dfc.context_id = ?)) ");
            params.add(jdbcCtx);
            params.add(jdbcCtx);
        }
        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (EXISTS (SELECT 1 FROM ").append(t("designation"))
                    .append(" d_kw WHERE d_kw.item_id = i.id AND LOWER(d_kw.value) LIKE ?)")
                    .append(" OR EXISTS (SELECT 1 FROM ").append(t("definition"))
                    .append(" df_kw WHERE df_kw.item_id = i.id AND LOWER(df_kw.value) LIKE ?)")
                    .append(" OR EXISTS (SELECT 1 FROM ").append(t("scoped_identifier"))
                    .append(" si_kw WHERE si_kw.identified_item_id = ai.id AND LOWER(si_kw.identifier) LIKE ?)) ");
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }
    }

    private void appendPagingParams(List<Object> params, Pageable pageable) {
        if (env.vendor() == DatabaseVendor.SQLSERVER) {
            params.add(pageable.getOffset());
            params.add(pageable.getPageSize());
        } else {
            params.add(pageable.getPageSize());
            params.add(pageable.getOffset());
        }
    }

    private Map<UUID, List<AssociationTargetRef>> loadTargetsForRows(
            StandardAssociationType type,
            String targetType,
            List<SourceRowWithFk> rows) {
        if (rows.isEmpty()) {
            return Map.of();
        }
        if (type == StandardAssociationType.DATA_ELEMENT_CONCEPT_DOMAIN) {
            List<UUID> decIds = rows.stream().map(r -> r.source().itemId()).distinct().toList();
            Map<UUID, List<UUID>> decToCdIds = loadDecToCdIds(decIds);
            List<UUID> allCdIds = decToCdIds.values().stream().flatMap(Collection::stream).distinct().toList();
            Map<UUID, AssociationTargetRef> cdRefs = loadRefsByItemIds(allCdIds);
            Map<UUID, List<AssociationTargetRef>> result = new HashMap<>();
            for (UUID decId : decIds) {
                List<AssociationTargetRef> refs = decToCdIds.getOrDefault(decId, List.of()).stream()
                        .map(cdRefs::get)
                        .filter(java.util.Objects::nonNull)
                        .toList();
                result.put(decId, refs);
            }
            return result;
        }
        List<UUID> fkIds = rows.stream()
                .map(SourceRowWithFk::fkTargetId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, AssociationTargetRef> refs = loadRefsByItemIds(fkIds, targetType);
        Map<UUID, List<AssociationTargetRef>> result = new HashMap<>();
        for (SourceRowWithFk row : rows) {
            if (row.fkTargetId() != null) {
                AssociationTargetRef ref = refs.get(row.fkTargetId());
                if (ref != null) {
                    result.put(row.source().itemId(), List.of(ref));
                }
            }
        }
        return result;
    }

    private Map<UUID, List<UUID>> loadDecToCdIds(List<UUID> decIds) {
        if (decIds.isEmpty()) {
            return Map.of();
        }
        String placeholders = String.join(",", decIds.stream().map(id -> "?").toList());
        String sql = "SELECT data_element_concept_id, conceptual_domain_id FROM " +
                t("data_element_concept_domain") +
                " WHERE data_element_concept_id IN (" + placeholders + ")";
        Object[] params = decIds.stream().map(env::toJdbcUuid).toArray();
        Map<UUID, List<UUID>> map = new LinkedHashMap<>();
        jdbcTemplate.query(sql, rs -> {
            UUID decId = DatabaseEnvironment.toUuid(rs.getObject("data_element_concept_id"));
            UUID cdId = DatabaseEnvironment.toUuid(rs.getObject("conceptual_domain_id"));
            if (decId != null && cdId != null) {
                map.computeIfAbsent(decId, k -> new ArrayList<>()).add(cdId);
            }
        }, params);
        return map;
    }

    private Map<UUID, AssociationTargetRef> loadRefsByItemIds(List<UUID> itemIds) {
        return loadRefsByItemIds(itemIds, null);
    }

    private Map<UUID, AssociationTargetRef> loadRefsByItemIds(List<UUID> itemIds, String knownType) {
        if (itemIds == null || itemIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> distinct = itemIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            return Map.of();
        }
        String placeholders = String.join(",", distinct.stream().map(id -> "?").toList());
        String itemTypeExpr = knownType != null
                ? "'" + knownType + "'"
                : io.github.matrixlane.metadataregistry.web.service.database.ItemTypeSql.itemTypeExprFor(
                        env, List.of("DataElement", "DataElementConcept", "ValueDomain", "ConceptualDomain"));
        String sql = "SELECT ai.id, i.id AS item_id, " + itemTypeExpr + " AS item_type, " +
                firstOne("d.value", t("designation") + " d", "d.item_id = i.id") + " AS item_label, " +
                firstOne("si.identifier", t("scoped_identifier") + " si", "si.identified_item_id = ai.id") + " AS identifier, " +
                firstOne("si.version", t("scoped_identifier") + " si", "si.identified_item_id = ai.id") + " AS version, " +
                "rs.registration_status " +
                "FROM " + t("administered_item") + " ai " +
                "JOIN " + t("registered_item") + " ii ON ai.id = ii.id " +
                "JOIN " + t("item") + " i ON ii.item_id = i.id " +
                "LEFT JOIN " + t("registration_state") + " rs ON ai.registration_state_id = rs.id " +
                "WHERE i.id IN (" + placeholders + ")";
        Object[] params = distinct.stream().map(env::toJdbcUuid).toArray();
        Map<UUID, AssociationTargetRef> result = new HashMap<>();
        jdbcTemplate.query(sql, rs -> {
            AssociationTargetRef ref = mapTargetRef(rs, rs.getString("item_type"));
            if (ref.itemId() != null) {
                result.put(ref.itemId(), ref);
            }
        }, params);
        return result;
    }

    private AssociationTargetRef mapTargetRef(ResultSet rs, String itemType) throws SQLException {
        String rawStatus = rs.getString("registration_status");
        RegistrationStatus status = rawStatus != null ? RegistrationStatus.valueOf(rawStatus) : null;
        return new AssociationTargetRef(
                DatabaseEnvironment.toUuid(rs.getObject("id")),
                DatabaseEnvironment.toUuid(rs.getObject("item_id")),
                itemType,
                rs.getString("item_label"),
                rs.getString("identifier"),
                rs.getString("version"),
                status);
    }

    private static double coverageRate(long total, long linked) {
        if (total <= 0) {
            return 0.0;
        }
        return Math.round((linked * 10000.0) / total) / 10000.0;
    }

    private record SourceRowWithFk(AssociationTargetRef source, UUID fkTargetId) {
    }

    private record CdCheckRow(AssociationTargetRef source, UUID decId, UUID vdId, UUID vdCdId) {
    }

    private record AssocMeta(String sourceTable, String sourceType, String targetType, String fkColumn) {
        static AssocMeta of(StandardAssociationType type) {
            return switch (type) {
                case DATA_ELEMENT_MEANING -> new AssocMeta(
                        "data_element", "DataElement", "DataElementConcept", "data_element_concept_id");
                case DATA_ELEMENT_DOMAIN -> new AssocMeta(
                        "data_element", "DataElement", "ValueDomain", "value_domain_id");
                case VALUE_DOMAIN_MEANING -> new AssocMeta(
                        "value_domain", "ValueDomain", "ConceptualDomain", "conceptual_domain_id");
                case DATA_ELEMENT_CONCEPT_DOMAIN -> new AssocMeta(
                        "data_element_concept", "DataElementConcept", "ConceptualDomain", null);
            };
        }
    }
}
