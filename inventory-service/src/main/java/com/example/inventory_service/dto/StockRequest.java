package com.example.inventory_service.dto;

import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.NotNull;

public record StockRequest(@NotNull @PositiveOrZero Integer onHand) { }
