package com.example.catalog_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code active} is optional on update; null leaves it unchanged. */
public record BrandRequest(@NotBlank @Size(max = 100) String name, Boolean active) { }
