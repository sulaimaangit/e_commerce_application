package com.example.auth_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Email and role are not editable here. A null/blank phone or avatar clears it. {@code version} is the version
 * the form was loaded with; if the account changed since, the update is refused with 409.
 */
public record ProfileUpdateRequest(
        @NotBlank(message = "Name is required") @Size(max = 100, message = "Name must be 2 to 100 characters")
        @Pattern(regexp = "[^\\p{Cntrl}<>]*", message = "Name can't contain line breaks or the characters < and >") String name,
        @Size(max = 30, message = "Phone number is too long") String phone,
        @Size(max = 1000, message = "Avatar link is too long") String avatarUrl,
        Long version) { }
