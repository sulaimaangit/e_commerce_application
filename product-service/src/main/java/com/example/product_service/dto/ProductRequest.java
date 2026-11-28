package com.example.product_service.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank @Size(max = 150) String name,
        @NotBlank @Size(max = 2000) String description,
        @NotNull @DecimalMin(value = "0.00", inclusive = false) BigDecimal price,
        @NotNull @PositiveOrZero Integer stockQuantity,
        @NotBlank @Size(max = 100) String brand,
        @NotBlank @Size(max = 100) String category,
        @NotBlank @Size(max = 100) String subCategory,
        @Size(max = 2048) @Pattern(regexp = "^$|^https?://.*$", message = "Image URL must use HTTP or HTTPS") String imageUrl
) { }
