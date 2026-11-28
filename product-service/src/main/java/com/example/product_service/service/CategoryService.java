package com.example.product_service.service;

import com.example.product_service.dto.CategoryRequest;
import com.example.product_service.entity.Category;
import java.util.List;

public interface CategoryService {
    List<Category> findAll();
    Category findById(Long id);
    Category create(CategoryRequest request);
    Category update(Long id, CategoryRequest request);
    void delete(Long id);
}
