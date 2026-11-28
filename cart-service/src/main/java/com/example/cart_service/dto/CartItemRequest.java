package com.example.cart_service.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Max;

public record CartItemRequest(@NotNull @Positive Long productId, @NotNull @Positive @Max(10000) Integer quantity) { }
