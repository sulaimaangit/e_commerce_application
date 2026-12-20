package com.example.auth_service.dto;

import jakarta.validation.constraints.NotBlank;

/** {@code currentPassword} is required unless the account has no password yet (Google-only). */
public record PasswordChangeRequest(String currentPassword,
        @NotBlank(message = "Enter a new password") String newPassword) { }
