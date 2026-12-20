package com.example.auth_service.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GoogleConfig {
    /** {@code GOOGLE_CLIENT_ID} is public (it ships to browsers); there is deliberately no client secret. */
    @Bean
    GoogleIdTokenVerifier googleIdTokenVerifier(@Value("${app.google.client-id:}") String clientId) {
        return GoogleIdTokenVerifier.forClient(clientId);
    }
}
