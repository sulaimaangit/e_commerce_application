package com.example.auth_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EmailChangeRequest(
        @NotBlank(message = "Enter the new email address") @Email(message = "Enter a valid email address")
        @Size(max = 255, message = "Email is too long") String newEmail,
        String currentPassword) { }
