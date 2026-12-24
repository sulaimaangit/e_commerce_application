package com.example.auth_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code currentPassword} is required unless the account has no password yet (Google-only). */
public record PasswordChangeRequest(@Size(max = 200, message = "Password is incorrect") String currentPassword,
        @NotBlank(message = "Enter a new password") @Size(max = 200, message = "Use 8 to 72 characters with at least one letter and one number.") String newPassword) { }
