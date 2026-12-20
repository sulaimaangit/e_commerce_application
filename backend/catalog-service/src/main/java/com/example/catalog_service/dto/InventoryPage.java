package com.example.catalog_service.dto;

import java.util.List;

/** {@code summary} counts every live product, regardless of the filters applied to {@code content}. */
public record InventoryPage(List<InventoryRow> content, int page, int size, long totalElements, int totalPages,
        Summary summary) {
    public record Summary(long totalProducts, long lowStock, long outOfStock) { }
}
