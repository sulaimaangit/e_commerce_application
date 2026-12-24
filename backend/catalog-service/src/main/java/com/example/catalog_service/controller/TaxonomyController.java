package com.example.catalog_service.controller;

import com.example.catalog_service.dto.CategoryRequest;
import com.example.catalog_service.dto.CategoryResponse;
import com.example.catalog_service.dto.SubcategoryRequest;
import com.example.catalog_service.dto.SubcategoryResponse;
import com.example.catalog_service.service.TaxonomyService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class TaxonomyController {
    private final TaxonomyService taxonomy;

    @GetMapping("/categories")
    public List<CategoryResponse> categories(@RequestParam(defaultValue = "false") boolean includeInactive,
            Authentication authentication) {
        return taxonomy.listCategories(Visibility.includeInactive(includeInactive, authentication));
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse createCategory(@Valid @RequestBody CategoryRequest request) {
        return taxonomy.createCategory(request);
    }

    @PutMapping("/categories/{id}")
    public CategoryResponse updateCategory(@PathVariable Long id, @Valid @RequestBody CategoryRequest request) {
        return taxonomy.updateCategory(id, request);
    }

    @PatchMapping("/categories/{id}/deactivate")
    public CategoryResponse deactivateCategory(@PathVariable Long id) {
        return taxonomy.deactivateCategory(id);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable Long id) {
        taxonomy.deleteCategory(id);
    }

    @GetMapping("/categories/{id}/subcategories")
    public List<SubcategoryResponse> subcategories(@PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean includeInactive, Authentication authentication) {
        return taxonomy.listSubcategories(id, Visibility.includeInactive(includeInactive, authentication));
    }

    @PostMapping("/categories/{id}/subcategories")
    @ResponseStatus(HttpStatus.CREATED)
    public SubcategoryResponse createSubcategory(@PathVariable Long id,
            @Valid @RequestBody SubcategoryRequest request) {
        return taxonomy.createSubcategory(id, request);
    }

    @PutMapping("/subcategories/{id}")
    public SubcategoryResponse updateSubcategory(@PathVariable Long id,
            @Valid @RequestBody SubcategoryRequest request) {
        return taxonomy.updateSubcategory(id, request);
    }

    @PatchMapping("/subcategories/{id}/deactivate")
    public SubcategoryResponse deactivateSubcategory(@PathVariable Long id) {
        return taxonomy.deactivateSubcategory(id);
    }

    @DeleteMapping("/subcategories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSubcategory(@PathVariable Long id) {
        taxonomy.deleteSubcategory(id);
    }
}
