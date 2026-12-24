package com.example.auth_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The email is checked by EmailPolicy (shape, 254 characters, disposable domains), the password by PasswordPolicy. */
public record RegisterRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 100, message = "Name must be at most 100 characters")
        @Pattern(regexp = "[^\\p{Cntrl}<>]*", message = "Name can't contain line breaks or the characters < and >")
        String name,

        @NotBlank(message = "Email is required")
        @Size(max = 320, message = "Email address must be at most 254 characters")
        String email,

        @Size(min = 8, message = "Password must be at least 8 characters")
        @NotBlank(message = "Password is required")
        String password
) {
}
