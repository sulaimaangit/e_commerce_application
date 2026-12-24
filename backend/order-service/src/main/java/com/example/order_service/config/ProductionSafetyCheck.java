package com.example.order_service.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Profile;

/**
 * Refuses to start the production profile with the stub payment provider, which confirms payments without
 * charging anyone. A staging stack can opt in with ALLOW_STUB_PAYMENTS=true.
 */
@Configuration(proxyBeanMethods = false)
@Profile("prod")
@Lazy(false)
public class ProductionSafetyCheck {
    private final String provider;
    private final boolean allowStub;

    public ProductionSafetyCheck(@Value("${app.payment.provider:stub}") String provider,
                                 @Value("${app.payment.allow-stub:false}") boolean allowStub) {
        this.provider = provider;
        this.allowStub = allowStub;
    }

    @PostConstruct
    void check() {
        if ("stub".equalsIgnoreCase(provider.trim()) && !allowStub) {
            throw new IllegalStateException("PAYMENT_PROVIDER=stub is not allowed with the prod profile: it marks "
                    + "orders paid without charging. Configure a real provider, or set ALLOW_STUB_PAYMENTS=true "
                    + "for a non-production stack.");
        }
    }
}
