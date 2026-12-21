package com.example.auth_service.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

public record AuthTokenResponse(
        Long id,
        String name,
        String email,
        String token,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean emailVerified
) {
    public AuthTokenResponse(Long id, String name, String email, String token) {
        this(id, name, email, token, null);
    }
}
