package io.github.matrixlane.metadataregistry.web.auth;

import io.github.matrixlane.metadataregistry.web.bootstrap.InitializationStatusProvider;
import io.github.matrixlane.metadataregistry.web.edition.DeploymentEdition;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 已初始化团队库在启动完成后补齐应急码。首次初始化由向导提交后触发。 */
@Component
@RequiredArgsConstructor
class TeamCredentialInitializer {
    private final InitializationStatusProvider status;
    private final AuthService auth;

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (status.isInitialized() && status.getEdition() == DeploymentEdition.TEAM) {
            auth.initEmergencyCode();
        }
    }
}
