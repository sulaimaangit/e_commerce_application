package com.example.auth_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GoogleLoginRequest(@NotBlank(message = "Google credential is required")
        @Size(max = 8192, message = "Google credential is too long") String idToken) { }
