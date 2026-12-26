package io.github.matrixlane.metadataregistry.web.dto.association;

import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;

import java.util.List;
import java.util.UUID;

/**
 * 关联明细钻取与多跳一致性核查分页行（add-mcp-association-analytics）。
 */
public record AssociationLinkRow(
        UUID id,
        UUID itemId,
        String itemType,
        String itemLabel,
        String identifier,
        String version,
        RegistrationStatus registrationStatus,
        List<AssociationTargetRef> targets,
        AssociationTargetRef dataElementConcept,
        AssociationTargetRef valueDomain,
        List<AssociationTargetRef> decConceptualDomains,
        AssociationTargetRef vdConceptualDomain,
        CdConsistencyStatus consistencyStatus) {
}
