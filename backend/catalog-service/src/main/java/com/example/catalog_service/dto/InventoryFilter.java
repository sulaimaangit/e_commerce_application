package com.example.catalog_service.dto;

/** {@code status} is IN_STOCK, LOW_STOCK or OUT_OF_STOCK. */
public record InventoryFilter(String query, Long brandId, Long categoryId, Long subcategoryId, String status) { }
