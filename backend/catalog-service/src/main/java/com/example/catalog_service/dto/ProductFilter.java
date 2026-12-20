package com.example.catalog_service.dto;

import java.math.BigDecimal;
import java.util.List;

/** Storefront/admin product filters. All fields are optional. */
public record ProductFilter(Long categoryId, Long subcategoryId, List<Long> brandIds, BigDecimal minPrice,
                            BigDecimal maxPrice, Boolean inStock, String query) {
    public ProductFilter {
        brandIds = brandIds == null ? List.of() : List.copyOf(brandIds);
        query = query == null || query.isBlank() ? null : query.trim();
    }
}
