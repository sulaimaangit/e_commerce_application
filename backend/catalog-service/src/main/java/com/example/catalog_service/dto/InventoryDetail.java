package com.example.catalog_service.dto;

import java.util.List;

/** The row plus its newest movements; {@code movementsTotal} may exceed {@code movements.size()}. */
public record InventoryDetail(InventoryRow stock, List<MovementResponse> movements, long movementsTotal) { }
