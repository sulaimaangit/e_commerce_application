package com.example.catalog_service.dto;

import java.time.Instant;

/**
 * One product's stock. {@code onHand} = {@code available} + {@code reserved}; {@code version} must be sent back
 * with any change so concurrent edits are detected.
 */
public record InventoryRow(Long productId, String sku, String name, String imageUrl, String brand, String category,
        String subcategory, int onHand, int reserved, int available, int lowStockThreshold, String status,
        Instant updatedAt, long version) { }
