package com.example.catalog_service.dto;

import com.example.catalog_service.entity.Category;
import java.util.List;

public record CategoryResponse(Long id, String name, String slug, String description, int displayOrder,
                               boolean active, List<SubcategoryResponse> subcategories) {
    public static CategoryResponse from(Category category, List<SubcategoryResponse> subcategories) {
        return new CategoryResponse(category.getId(), category.getName(), category.getSlug(),
                category.getDescription(), category.getDisplayOrder(), category.isActive(), subcategories);
    }
}
