package com.example.catalog_service.dto;

import com.example.catalog_service.entity.Product;
import java.math.BigDecimal;

/**
 * {@code brand}, {@code category} and {@code subCategory} are display names (kept from the previous contract);
 * the ids are new and additive.
 */
public record ProductResponse(Long id, String name, String description, BigDecimal price,
                              Integer stockQuantity, String brand, String category,
                              String subCategory, String imageUrl,
                              Long brandId, Long categoryId, Long subcategoryId, String sku) {
    public static ProductResponse from(Product product, int stockQuantity) {
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(), product.getPrice(),
                stockQuantity, product.getBrand().getName(), product.getCategory().getName(),
                product.getSubcategory() == null ? null : product.getSubcategory().getName(),
                product.getImageUrl(), product.getBrand().getId(), product.getCategory().getId(),
                product.getSubcategory() == null ? null : product.getSubcategory().getId(), product.getSku());
    }
}
