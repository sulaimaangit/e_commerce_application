package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.auth_service.controller.AuthController;
import com.example.auth_service.dto.AuthResponse;
import com.example.auth_service.dto.LoginRequest;
import com.example.auth_service.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

class AuthControllerTest {

    @Test
    void legacyModeReturnsRefreshTokenInBodyWithoutCookie() {
        AuthService authService = mock(AuthService.class);
        AuthResponse tokens = new AuthResponse(1L, "Test User", "user@example.com", "access", "refresh");
        when(authService.login(any(LoginRequest.class), any())).thenReturn(tokens);

        var response = new AuthController(authService, false, false, 604_800_000, null, "", null, null, null)
                .login(new LoginRequest("user@example.com", "password"),
                        new org.springframework.mock.web.MockHttpServletRequest());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(tokens);
        assertThat(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE)).isNull();
    }
}
