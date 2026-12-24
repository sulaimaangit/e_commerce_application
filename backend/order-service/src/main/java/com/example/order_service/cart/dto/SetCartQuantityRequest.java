package com.example.order_service.cart.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** The new quantity for one cart line (replaces the old one; use DELETE to remove the line). */
public record SetCartQuantityRequest(@NotNull @Min(1) @Max(100) Integer quantity) { }
