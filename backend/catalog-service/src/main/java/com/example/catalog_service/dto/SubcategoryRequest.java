package com.example.catalog_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record SubcategoryRequest(@NotBlank @Size(max = 100) String name, @PositiveOrZero Integer displayOrder,
                                 Boolean active) { }
