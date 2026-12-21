package com.example.auth_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A single-use token from an emailed link. */
public record TokenRequest(@NotBlank(message = "Token is required") @Size(max = 128, message = "Token is invalid") String token) {
}
