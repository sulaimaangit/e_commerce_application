package com.example.auth_service.dto;

public record AuthTokenResponse(
        Long id,
        String name,
        String email,
        String token
) {
}
