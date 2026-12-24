package com.example.catalog_service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record ProductRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 1000) String description,
        @NotNull @DecimalMin("0.01") BigDecimal price,
        @NotNull @PositiveOrZero Integer stockQuantity,
        @NotNull Long brandId,
        @NotNull Long categoryId,
        Long subcategoryId,
        @Size(max = 1000) @Pattern(regexp = "\\s*(https?://\\S+\\s*)?", message = "Enter a full http(s) image address")
        String imageUrl,
        /** Extra gallery images; null leaves the current ones, an empty list removes them. */
        @Size(max = 8, message = "Add at most 8 extra images")
        List<@NotBlank @Size(max = 1000) @Pattern(regexp = "\\s*https?://\\S+\\s*", message = "Enter a full http(s) image address")
                String> images,
        /** Specification rows; null leaves the current ones, an empty list removes them. */
        @Size(max = 30, message = "Add at most 30 specifications") List<@Valid SpecRequest> specs) {

    /** The request before gallery and specifications existed: both stay as they are. */
    public ProductRequest(String name, String description, BigDecimal price, Integer stockQuantity, Long brandId,
            Long categoryId, Long subcategoryId, String imageUrl) {
        this(name, description, price, stockQuantity, brandId, categoryId, subcategoryId, imageUrl, null, null);
    }

    public record SpecRequest(@NotBlank @Size(max = 80) String label, @NotBlank @Size(max = 300) String value) { }
}
