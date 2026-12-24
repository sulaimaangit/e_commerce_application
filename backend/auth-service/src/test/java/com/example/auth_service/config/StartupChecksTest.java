package com.example.auth_service.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StartupChecksTest {

    @ParameterizedTest
    @ValueSource(strings = {"replace-with-a-local-admin-password1", "load-from-secrets-manager1", "admin123", "short1", "onlyletters"})
    void unusableAdministratorPasswordsAreRefusedEverywhere(String password) {
        assertThat(BootstrapAdmin.problem(password, false)).isNotNull();
        assertThat(BootstrapAdmin.problem(password, true)).isNotNull();
    }

    @Test
    void productionAlsoNeedsALongerOne() {
        assertThat(BootstrapAdmin.problem("Tolerable9", false)).isNull();
        assertThat(BootstrapAdmin.problem("Tolerable9", true)).contains("12");
        assertThat(BootstrapAdmin.problem("Rather-Longer-Phrase-9", true)).isNull();
    }

    @Test
    void productionRefusesCookieSettingsThatExposeSessions() {
        assertThatThrownBy(() -> new ProductionSafetyCheck("https://shop.example", false, true).check()).hasMessageContaining("COOKIE_ENABLED");
        assertThatThrownBy(() -> new ProductionSafetyCheck("https://shop.example", true, false).check()).hasMessageContaining("COOKIE_SECURE");
        assertThatCode(() -> new ProductionSafetyCheck("https://shop.example", true, true).check()).doesNotThrowAnyException();
    }
}
