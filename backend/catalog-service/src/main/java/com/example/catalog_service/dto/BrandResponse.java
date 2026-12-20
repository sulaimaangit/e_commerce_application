package com.example.catalog_service.dto;

import com.example.catalog_service.entity.Brand;

public record BrandResponse(Long id, String name, String slug, boolean active) {
    public static BrandResponse from(Brand brand) {
        return new BrandResponse(brand.getId(), brand.getName(), brand.getSlug(), brand.isActive());
    }
}
