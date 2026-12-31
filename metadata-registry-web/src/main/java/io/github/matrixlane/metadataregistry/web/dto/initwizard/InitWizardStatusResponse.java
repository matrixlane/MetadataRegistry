package io.github.matrixlane.metadataregistry.web.dto.initwizard;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.matrixlane.metadataregistry.web.edition.DeploymentEdition;
import io.github.matrixlane.metadataregistry.web.edition.EditionCapability;

import java.util.Set;

public record InitWizardStatusResponse(
    boolean initialized,
    String edition
) {
    @JsonProperty("capabilities")
    public Set<EditionCapability> capabilities() {
        return EditionCapability.available(initialized, edition == null ? null : DeploymentEdition.valueOf(edition));
    }
}
