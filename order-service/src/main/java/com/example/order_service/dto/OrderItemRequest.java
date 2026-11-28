package com.example.order_service.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record OrderItemRequest(@NotNull @Positive Long productId,
        @NotNull @Positive @Max(100) Integer quantity) { }
