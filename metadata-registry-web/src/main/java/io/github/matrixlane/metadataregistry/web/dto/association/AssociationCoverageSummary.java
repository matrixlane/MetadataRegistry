package io.github.matrixlane.metadataregistry.web.dto.association;

import java.util.List;

/**
 * 单类标准关联的覆盖率统计结果（add-mcp-association-analytics）。
 */
public record AssociationCoverageSummary(
        String associationType,
        String sourceType,
        String targetType,
        long totalCount,
        long linkedCount,
        long unlinkedCount,
        double coverageRate,
        boolean allLinked,
        List<AssociationCoverageGroup> groups) {
}
