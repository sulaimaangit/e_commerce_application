package com.example.order_service.client;

import java.math.BigDecimal;

public record ProductDetails(Long id, String name, String description, BigDecimal price,
        Integer stockQuantity, String brand, String category, String subCategory, String imageUrl) { }
