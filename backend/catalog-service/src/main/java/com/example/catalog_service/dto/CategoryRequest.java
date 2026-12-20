package com.example.catalog_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** {@code displayOrder} and {@code active} are optional; null means default on create, unchanged on update. */
public record CategoryRequest(@NotBlank @Size(max = 100) String name, @Size(max = 500) String description,
                              @PositiveOrZero Integer displayOrder, Boolean active) { }
