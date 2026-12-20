package com.example.auth_service.dto;

import com.example.auth_service.entity.UserAuth;
import java.time.Instant;

public record AdminUserSummary(Long id, String name, String email, String phone, String role, String status,
        String provider, Instant createdAt, Instant lastLoginAt) {
    public static AdminUserSummary from(UserAuth u) {
        return new AdminUserSummary(u.getId(), u.getName(), u.getEmail(), u.getPhone(), u.getRole(),
                u.getStatus().name(), u.getAuthProvider().name(), u.getCreatedAt(), u.getLastLoginAt());
    }
}
