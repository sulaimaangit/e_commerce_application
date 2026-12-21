package com.example.auth_service.dto;

import jakarta.validation.constraints.NotBlank;

/** The address itself is checked by EmailPolicy (trim, lower-case, shape, 254 characters, disposable domains). */
public record EmailChangeRequest(
        @NotBlank(message = "Enter the new email address") String newEmail,
        String currentPassword) { }
