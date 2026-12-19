package com.example.catalog_service.dto;

import com.example.catalog_service.entity.Product;
import java.math.BigDecimal;

public record ProductResponse(Long id, String name, String description, BigDecimal price,
                              Integer stockQuantity, String brand, String category,
                              String subCategory, String imageUrl) {
    public static ProductResponse from(Product product, int stockQuantity) {
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(), product.getPrice(),
                stockQuantity, product.getBrand(), product.getCategory(), product.getSubCategory(), product.getImageUrl());
    }
}
