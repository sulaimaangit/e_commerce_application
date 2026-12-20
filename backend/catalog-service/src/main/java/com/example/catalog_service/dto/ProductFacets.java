package com.example.catalog_service.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Counts per dimension. Each dimension is counted with its own filter removed so the sidebar still shows the
 * alternatives to the current selection.
 */
public record ProductFacets(List<Facet> brands, List<Facet> categories, List<SubcategoryFacet> subcategories,
                            BigDecimal minPrice, BigDecimal maxPrice) {
    public record Facet(Long id, String name, long count) { }

    public record SubcategoryFacet(Long id, Long categoryId, String name, long count) { }
}
