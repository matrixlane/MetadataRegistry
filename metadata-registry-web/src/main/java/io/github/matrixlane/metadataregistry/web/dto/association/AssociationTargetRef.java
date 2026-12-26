package io.github.matrixlane.metadataregistry.web.dto.association;

import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;

import java.util.UUID;

/**
 * 关联对端或链路节点条目摘要（add-mcp-association-analytics）。
 */
public record AssociationTargetRef(
        UUID id,
        UUID itemId,
        String itemType,
        String itemLabel,
        String identifier,
        String version,
        RegistrationStatus registrationStatus) {
}
