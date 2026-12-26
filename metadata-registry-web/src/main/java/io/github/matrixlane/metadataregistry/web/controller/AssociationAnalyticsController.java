package io.github.matrixlane.metadataregistry.web.controller;

import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import io.github.matrixlane.metadataregistry.web.common.ApiCodes;
import io.github.matrixlane.metadataregistry.web.common.ApiResponse;
import io.github.matrixlane.metadataregistry.web.common.BusinessException;
import io.github.matrixlane.metadataregistry.web.common.PageResponse;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationCoverageSummary;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationLinkRow;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationQueryMode;
import io.github.matrixlane.metadataregistry.web.dto.association.StandardAssociationType;
import io.github.matrixlane.metadataregistry.web.service.AssociationAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * 核心四实体标准关联统计与复杂查询只读 REST 端点（add-mcp-association-analytics）。
 */
@RestController
@RequestMapping("/api/v1/associations")
@RequiredArgsConstructor
public class AssociationAnalyticsController {

    private final AssociationAnalyticsService analyticsService;

    @GetMapping("/coverage")
    public ApiResponse<List<AssociationCoverageSummary>> coverage(
            @RequestParam(required = false) String associationType,
            @RequestParam(required = false) RegistrationStatus registrationStatus,
            @RequestParam(required = false) UUID registrationAuthorityId,
            @RequestParam(required = false) UUID namespaceId,
            @RequestParam(required = false) UUID contextId,
            @RequestParam(required = false) String groupBy) {
        StandardAssociationType type = parseAssociationType(associationType);
        boolean groupByStatus = parseGroupByStatus(groupBy);
        return ApiResponse.ok(analyticsService.getCoverage(
                type, registrationStatus, registrationAuthorityId, namespaceId, contextId, groupByStatus));
    }

    @GetMapping("/query")
    public ApiResponse<PageResponse<AssociationLinkRow>> query(
            @RequestParam(required = false) String associationType,
            @RequestParam(required = false, defaultValue = "ALL") String mode,
            @RequestParam(required = false) UUID sourceId,
            @RequestParam(required = false) UUID targetId,
            @RequestParam(required = false) String consistencyFilter,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) RegistrationStatus registrationStatus,
            @RequestParam(required = false) UUID registrationAuthorityId,
            @RequestParam(required = false) UUID namespaceId,
            @RequestParam(required = false) UUID contextId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        StandardAssociationType type = parseAssociationType(associationType);
        AssociationQueryMode parsedMode = AssociationQueryMode.parseOrDefault(mode, AssociationQueryMode.ALL);
        int boundedPage = Math.max(0, page);
        int boundedSize = Math.min(100, Math.max(1, size));
        return ApiResponse.ok(PageResponse.of(analyticsService.queryLinks(
                type, parsedMode, sourceId, targetId, consistencyFilter, q,
                registrationStatus, registrationAuthorityId, namespaceId, contextId,
                PageRequest.of(boundedPage, boundedSize))));
    }

    private static StandardAssociationType parseAssociationType(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return StandardAssociationType.fromPath(raw.trim());
        } catch (BusinessException e) {
            throw new BusinessException(ApiCodes.VALIDATION_FAILED, e.getMessage());
        }
    }

    private static boolean parseGroupByStatus(String groupBy) {
        if (groupBy == null || groupBy.isBlank()) {
            return false;
        }
        if ("registrationStatus".equalsIgnoreCase(groupBy.trim())) {
            return true;
        }
        throw new BusinessException(ApiCodes.VALIDATION_FAILED, "不支持的分组字段 groupBy：" + groupBy);
    }
}
