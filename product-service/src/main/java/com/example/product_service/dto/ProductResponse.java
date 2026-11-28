package com.example.product_service.dto;

import com.example.product_service.entity.Product;
import java.math.BigDecimal;
import java.time.Instant;

public record ProductResponse(
        Long id,
        String name,
        String description,
        BigDecimal price,
        Integer stockQuantity,
        String brand,
        String category,
        String subCategory,
        String imageUrl,
        Instant createdAt,
        Instant lastModifiedDate) {

    public static ProductResponse from(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(), product.getPrice(),
                product.getStockQuantity(), product.getBrand(), product.getCategory(), product.getSubCategory(),
                product.getImageUrl(), product.getCreatedAt(), product.getLastModifiedDate());
    }
}
