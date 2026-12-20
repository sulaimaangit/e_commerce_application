package com.example.catalog_service.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** {@code expectedVersion} is optional; when sent it must match the current version. */
public record ThresholdRequest(@NotNull @PositiveOrZero @Max(1_000_000) Integer lowStockThreshold,
        Long expectedVersion) { }
