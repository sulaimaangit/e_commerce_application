package com.example.catalog_service.dto;

import java.math.BigDecimal;
import java.util.List;

/** Storefront/admin product filters. All fields are optional. */
public record ProductFilter(Long categoryId, Long subcategoryId, List<Long> brandIds, BigDecimal minPrice,
                            BigDecimal maxPrice, Boolean inStock, String query) {
    private static final int MAX_QUERY = 100;

    public ProductFilter {
        brandIds = brandIds == null ? List.of() : List.copyOf(brandIds);
        query = query == null || query.isBlank() ? null : query.trim();
        // the search runs through five text columns for anyone who asks; no real search is longer than this
        if (query != null && query.length() > MAX_QUERY) query = query.substring(0, MAX_QUERY);
    }
}
