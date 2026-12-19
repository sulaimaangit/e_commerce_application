package com.example.auth_service.dto;

public record AuthResponse(
        Long id,
        String name,
        String email,
        String token,
        String refreshToken
) {
}
