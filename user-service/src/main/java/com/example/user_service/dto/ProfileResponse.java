package com.example.user_service.dto;

import com.example.user_service.entity.UserProfile;
import java.time.Instant;

public record ProfileResponse(Long id, String email, String displayName, String phone,
        Instant createdAt, Instant updatedAt) {
    public static ProfileResponse from(UserProfile profile) {
        return new ProfileResponse(profile.getId(), profile.getAuthSubject(), profile.getDisplayName(),
                profile.getPhone(), profile.getCreatedAt(), profile.getUpdatedAt());
    }
}
