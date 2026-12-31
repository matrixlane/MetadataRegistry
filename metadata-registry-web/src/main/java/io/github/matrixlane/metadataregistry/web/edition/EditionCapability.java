package io.github.matrixlane.metadataregistry.web.edition;

import io.github.matrixlane.metadataregistry.web.service.SystemSettingService;
import org.springframework.security.access.AccessDeniedException;

import java.util.Set;

/** 版本只决定功能是否存在。角色与业务资格仍由原有规则校验。 */
public enum EditionCapability {
    OWN_PROFILE, USER_MANAGEMENT, CREDENTIALS, ACCOUNT_ASSIGNMENT, JOINT_APPROVAL;

    public static Set<EditionCapability> available(boolean initialized, DeploymentEdition edition) {
        if (!initialized || edition == null) return Set.of();
        return switch (edition) {
            case PERSONAL -> Set.of(OWN_PROFILE);
            case TEAM -> java.util.EnumSet.allOf(EditionCapability.class);
            default -> Set.of();
        };
    }

    public void require(SystemSettingService settings) {
        if (!available(settings.isInitialized(), settings.getEdition()).contains(this)) {
            throw new AccessDeniedException("当前部署版本不支持此操作");
        }
    }
}
