package com.example.auth_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @Email(message = "Email must be valid")
        @NotBlank(message = "Email is required")
        @Size(max = 320, message = "Email must be valid")
        String email,

        @NotBlank(message = "Password is required")
        @Size(max = 200, message = "Password is too long")
        String password
) {
}
