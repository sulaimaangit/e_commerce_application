package com.example.auth_service.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

public record AuthResponse(
        Long id,
        String name,
        String email,
        String token,
        String refreshToken,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean emailVerified
) {
    public AuthResponse(Long id, String name, String email, String token, String refreshToken) {
        this(id, name, email, token, refreshToken, null);
    }
}
