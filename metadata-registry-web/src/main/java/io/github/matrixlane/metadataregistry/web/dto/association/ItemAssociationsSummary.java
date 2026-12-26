package io.github.matrixlane.metadataregistry.web.dto.association;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * {@code get-item-detail} 对核心四实体附带的直接关联摘要（add-mcp-association-analytics）。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ItemAssociationsSummary(
        AssociationTargetRef dataElementConcept,
        AssociationTargetRef valueDomain,
        AssociationTargetRef conceptualDomain,
        List<AssociationTargetRef> conceptualDomains,
        Long referencingDataElementCount,
        Long referencingValueDomainCount,
        Long referencingDataElementConceptCount) {
}
