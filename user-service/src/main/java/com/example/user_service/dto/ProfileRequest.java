package com.example.user_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ProfileRequest(
        @NotBlank @Size(max = 150) String displayName,
        @Pattern(regexp = "^$|^[+0-9() .-]{7,30}$", message = "Phone number is invalid") String phone) { }
