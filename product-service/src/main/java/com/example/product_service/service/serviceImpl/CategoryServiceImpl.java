package com.example.product_service.service.serviceImpl;

import com.example.product_service.dto.CategoryRequest;
import com.example.product_service.entity.Category;
import com.example.product_service.repository.CategoryRepository;
import com.example.product_service.service.CategoryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {
    private final CategoryRepository categoryRepository;

    @Override
    @Transactional(readOnly = true)
    public List<Category> findAll() {
        return categoryRepository.findAll(org.springframework.data.domain.Sort.by("name").ascending());
    }

    @Override
    @Transactional(readOnly = true)
    public Category findById(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
    }

    @Override
    public Category create(CategoryRequest request) {
        String name = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Category name already exists");
        }
        return categoryRepository.save(apply(new Category(), request));
    }

    @Override
    public Category update(Long id, CategoryRequest request) {
        Category category = findById(id);
        String name = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Category name already exists");
        }
        return categoryRepository.save(apply(category, request));
    }

    @Override
    public void delete(Long id) {
        categoryRepository.delete(findById(id));
    }

    private Category apply(Category category, CategoryRequest request) {
        category.setName(request.name().trim());
        category.setDescription(request.description() == null ? null : request.description().trim());
        return category;
    }
}
