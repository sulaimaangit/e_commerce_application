package com.example.cart_service.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record QuantityRequest(@NotNull @Positive @Max(10000) Integer quantity) { }
