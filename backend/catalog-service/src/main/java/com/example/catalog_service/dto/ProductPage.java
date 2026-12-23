package com.example.catalog_service.dto;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * One page of products, in the same shape as every other list in the API ({@code page} is zero-based).
 * Serializing Spring's {@code Page} directly leaks its internal layout ({@code number}, {@code pageable}, ...)
 * and is not a stable JSON contract.
 */
public record ProductPage(List<ProductResponse> content, int page, int size, long totalElements, int totalPages) {
    public static ProductPage from(Page<ProductResponse> page) {
        return new ProductPage(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(),
                page.getTotalPages());
    }
}
