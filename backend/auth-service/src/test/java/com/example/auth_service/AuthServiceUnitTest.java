package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.auth_service.dto.AuthResponse;
import com.example.auth_service.dto.RegisterRequest;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.repository.RefreshTokenSessionRepo;
import com.example.auth_service.repository.AuthRepo;
import com.example.auth_service.security.JwtService;
import com.example.auth_service.security.JwtService.RefreshTokenClaims;
import com.example.auth_service.service.RefreshTokenRevocationService;
import com.example.auth_service.service.serviceImpl.AuthServiceImpl;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceUnitTest {

    @Mock AuthRepo authRepo;
    @Mock RefreshTokenSessionRepo refreshTokens;
    @Mock RefreshTokenRevocationService refreshTokenRevocationService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @org.mockito.Spy com.example.auth_service.support.EmailPolicy emailPolicy = new com.example.auth_service.support.EmailPolicy("");
    @Mock com.example.auth_service.service.EmailVerificationService verification;
    @Mock com.example.auth_service.service.EmailOwnership emailOwnership;
    @Mock com.example.auth_service.service.EmailTokenService emailTokens;
    @Mock com.example.auth_service.repository.UserAddressRepo addresses;
    @Mock com.example.auth_service.service.PasswordAttemptLimiter attempts;
    @InjectMocks AuthServiceImpl authService;

    @Test
    void registerNormalizesEmailAndReturnsAccessAndRefreshTokens() {
        when(emailOwnership.available("user@example.com", null)).thenReturn(true);
        when(passwordEncoder.encode("StrongPass123")).thenReturn("encoded-password");
        when(authRepo.save(any(UserAuth.class))).thenAnswer(invocation -> {
            UserAuth user = invocation.getArgument(0);
            user.setId(42L);
            return user;
        });
        when(jwtService.generateAccessToken(any(UserAuth.class), any(java.util.UUID.class))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(any(UserAuth.class), any(UUID.class))).thenReturn("refresh-token");
        when(jwtService.extractRefreshClaims("refresh-token")).thenReturn(new RefreshTokenClaims(
                "user@example.com", UUID.randomUUID(), Instant.now().plusSeconds(600), false));

        AuthResponse response = authService.register(new RegisterRequest(
                "  Test User  ", " User@Example.com ", "StrongPass123"));

        assertThat(response.id()).isEqualTo(42L);
        assertThat(response.email()).isEqualTo("user@example.com");
        assertThat(response.token()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isEqualTo("refresh-token");
        verify(passwordEncoder).encode("StrongPass123");
        verify(verification).sendInitial(any(UserAuth.class), org.mockito.ArgumentMatchers.isNull()); // the verification mail
    }
}
