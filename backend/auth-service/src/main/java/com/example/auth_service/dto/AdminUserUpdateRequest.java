package com.example.auth_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Administrators may correct a name and phone only: never roles, emails or passwords. */
public record AdminUserUpdateRequest(
        @NotBlank(message = "Name is required") @Size(max = 100, message = "Name must be 2 to 100 characters") String name,
        @Size(max = 30, message = "Phone number is too long") String phone,
        Long version) { }
