package com.example.order_service.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ProductionSafetyCheckTest {
    @Test
    void refusesTheStubProviderUnlessExplicitlyAllowed() {
        assertThatThrownBy(() -> new ProductionSafetyCheck("stub", false).check())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("PAYMENT_PROVIDER=stub");
        assertThatThrownBy(() -> new ProductionSafetyCheck(" STUB ", false).check())
                .isInstanceOf(IllegalStateException.class);
        assertThatCode(() -> new ProductionSafetyCheck("stub", true).check()).doesNotThrowAnyException();
        assertThatCode(() -> new ProductionSafetyCheck("stripe", false).check()).doesNotThrowAnyException();
    }
}
