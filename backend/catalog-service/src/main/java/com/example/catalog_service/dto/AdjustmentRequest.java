package com.example.catalog_service.dto;

import com.example.catalog_service.entity.MovementType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * RESTOCK adds {@code quantity}, WRITE_OFF removes it, ADJUSTMENT sets on-hand to {@code quantity}.
 * {@code expectedVersion} is the {@code version} the admin was looking at.
 */
public record AdjustmentRequest(@NotNull MovementType type, @NotNull @PositiveOrZero @Max(10_000_000) Integer quantity,
        @NotBlank @Size(max = 60) String reason, @Size(max = 300) String note, @NotNull Long expectedVersion) { }
