package com.example.auth_service.support;

import com.example.auth_service.security.GoogleIdTokenVerifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Makes the app trust Google tokens signed with the test key instead of calling Google. */
@TestConfiguration
public class GoogleTestConfig {
    @Bean @Primary
    GoogleIdTokenVerifier testGoogleVerifier() {
        return GoogleTestTokens.verifier();
    }
}
