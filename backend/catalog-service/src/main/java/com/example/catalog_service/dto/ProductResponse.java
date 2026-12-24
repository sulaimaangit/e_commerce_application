package com.example.catalog_service.dto;

import com.example.catalog_service.entity.Product;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;

/**
 * {@code brand}, {@code category} and {@code subCategory} are display names (kept from the previous contract);
 * the ids are new and additive.
 */
public record ProductResponse(Long id, String name, String description, BigDecimal price,
                              Integer stockQuantity, String brand, String category,
                              String subCategory, String imageUrl,
                              Long brandId, Long categoryId, Long subcategoryId, String sku,
                              @JsonInclude(JsonInclude.Include.NON_NULL) List<String> images,
                              @JsonInclude(JsonInclude.Include.NON_NULL) List<Spec> specs) {
    public record Spec(String label, String value) { }

    /** For lists: gallery and specifications are left out so listing never loads them. */
    public static ProductResponse from(Product product, int stockQuantity) {
        return of(product, stockQuantity, null, null);
    }

    /** For the product page and admin edits: includes the gallery and specifications. */
    public static ProductResponse detailed(Product product, int stockQuantity) {
        return of(product, stockQuantity, List.copyOf(product.getImages()),
                product.getSpecs().stream().map(s -> new Spec(s.getLabel(), s.getValue())).toList());
    }

    private static ProductResponse of(Product product, int stockQuantity, List<String> images, List<Spec> specs) {
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(), product.getPrice(),
                stockQuantity, product.getBrand().getName(), product.getCategory().getName(),
                product.getSubcategory() == null ? null : product.getSubcategory().getName(),
                product.getImageUrl(), product.getBrand().getId(), product.getCategory().getId(),
                product.getSubcategory() == null ? null : product.getSubcategory().getId(), product.getSku(),
                images, specs);
    }
}
