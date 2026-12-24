package com.example.auth_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Administrators may correct a name and phone only: never roles, emails or passwords. */
public record AdminUserUpdateRequest(
        @NotBlank(message = "Name is required") @Size(max = 100, message = "Name must be 2 to 100 characters")
        @Pattern(regexp = "[^\\p{Cntrl}<>]*", message = "Name can't contain line breaks or the characters < and >") String name,
        @Size(max = 30, message = "Phone number is too long") String phone,
        Long version) { }
