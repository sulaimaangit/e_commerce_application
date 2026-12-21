package com.example.auth_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "Token is required") @Size(max = 128, message = "Token is invalid") String token,
        @NotBlank(message = "Password is required") String newPassword) {
}
