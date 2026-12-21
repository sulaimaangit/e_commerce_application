package com.example.auth_service.dto;

import com.example.auth_service.entity.UserAuth;
import java.time.Instant;

/** An account as its owner sees it. Never carries the password hash, refresh tokens or Google's subject. */
public record ProfileResponse(Long id, String name, String email, String role, String phone, String avatarUrl,
        String provider, boolean hasPassword, boolean googleLinked, Instant createdAt, Instant lastLoginAt,
        Long version, boolean emailVerified) {
    public static ProfileResponse from(UserAuth user) {
        return new ProfileResponse(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.getPhone(),
                user.getAvatarUrl(), user.getAuthProvider().name(), user.hasPassword(),
                user.getGoogleSubject() != null, user.getCreatedAt(), user.getLastLoginAt(), user.getVersion(),
                user.isEmailVerified());
    }
}
