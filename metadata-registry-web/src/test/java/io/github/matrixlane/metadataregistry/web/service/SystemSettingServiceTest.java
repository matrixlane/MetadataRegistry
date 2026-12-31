package io.github.matrixlane.metadataregistry.web.service;

import io.github.matrixlane.metadataregistry.web.repository.SystemSettingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class SystemSettingServiceTest {
    @Mock private SystemSettingRepository repository;
    @InjectMocks private SystemSettingService service;

    @Test
    void personalHidesRegistrationSettingsWithoutWritingThem() {
        when(repository.findById("system.initialized")).thenReturn(Optional.of(new io.github.matrixlane.metadataregistry.web.entity.SystemSetting("system.initialized", "true")));
        when(repository.findById("system.edition")).thenReturn(Optional.of(new io.github.matrixlane.metadataregistry.web.entity.SystemSetting("system.edition", "PERSONAL")));
        org.mockito.Mockito.lenient().when(repository.findById("system.allow_user_registration")).thenReturn(Optional.of(new io.github.matrixlane.metadataregistry.web.entity.SystemSetting("system.allow_user_registration", "true")));

        assertThat(service.isAllowUserRegistration()).isFalse();
        assertThatThrownBy(service::isNewUserRequireAudit).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.setAllowUserRegistration(true)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.setNewUserRequireAudit(true)).isInstanceOf(AccessDeniedException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void teamKeepsOriginalRegistrationSettings() {
        when(repository.findById("system.initialized")).thenReturn(Optional.of(new io.github.matrixlane.metadataregistry.web.entity.SystemSetting("system.initialized", "true")));
        when(repository.findById("system.edition")).thenReturn(Optional.of(new io.github.matrixlane.metadataregistry.web.entity.SystemSetting("system.edition", "TEAM")));
        when(repository.findById("system.allow_user_registration")).thenReturn(Optional.of(new io.github.matrixlane.metadataregistry.web.entity.SystemSetting("system.allow_user_registration", "true")));

        assertThat(service.isAllowUserRegistration()).isTrue();
        assertThat(service.isNewUserRequireAudit()).isFalse();
    }
}
