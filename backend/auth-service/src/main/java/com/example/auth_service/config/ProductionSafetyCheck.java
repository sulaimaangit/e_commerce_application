package com.example.auth_service.config;

import jakarta.annotation.PostConstruct;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Profile;

/** Refuses to start the production profile with settings that would expose customers' sign-in sessions. */
@Configuration(proxyBeanMethods = false)
@Profile("prod")
@Lazy(false)
public class ProductionSafetyCheck {
    private final String baseUrl;
    private final boolean cookieEnabled;
    private final boolean cookieSecure;

    public ProductionSafetyCheck(@Value("${app.base-url}") String baseUrl,
            @Value("${app.auth.refresh-cookie.enabled:true}") boolean cookieEnabled,
            @Value("${app.auth.refresh-cookie.secure:false}") boolean cookieSecure) {
        this.baseUrl = baseUrl.trim().toLowerCase(Locale.ROOT);
        this.cookieEnabled = cookieEnabled;
        this.cookieSecure = cookieSecure;
    }

    @PostConstruct
    void check() {
        if (!cookieEnabled) {
            throw new IllegalStateException("AUTH_REFRESH_COOKIE_ENABLED=false is not allowed with the prod profile: it "
                    + "hands the seven-day refresh token to scripts in the page instead of an HttpOnly cookie.");
        }
        if (baseUrl.startsWith("https://") && !cookieSecure) {
            throw new IllegalStateException("AUTH_REFRESH_COOKIE_SECURE=false is not allowed on an https:// site: the "
                    + "refresh cookie could be sent over plain HTTP.");
        }
    }
}
