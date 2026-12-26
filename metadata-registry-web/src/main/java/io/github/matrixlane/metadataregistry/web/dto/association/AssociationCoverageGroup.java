package io.github.matrixlane.metadataregistry.web.dto.association;

import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;

/**
 * 按注册状态分组的关联覆盖率统计行（add-mcp-association-analytics）。
 */
public record AssociationCoverageGroup(
        RegistrationStatus registrationStatus,
        long totalCount,
        long linkedCount,
        long unlinkedCount,
        double coverageRate,
        boolean allLinked) {
}
