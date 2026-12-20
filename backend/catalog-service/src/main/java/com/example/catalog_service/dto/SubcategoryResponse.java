package com.example.catalog_service.dto;

import com.example.catalog_service.entity.Subcategory;

public record SubcategoryResponse(Long id, Long categoryId, String name, String slug, int displayOrder,
                                  boolean active) {
    public static SubcategoryResponse from(Subcategory subcategory) {
        return new SubcategoryResponse(subcategory.getId(), subcategory.getCategory().getId(),
                subcategory.getName(), subcategory.getSlug(), subcategory.getDisplayOrder(), subcategory.isActive());
    }
}
