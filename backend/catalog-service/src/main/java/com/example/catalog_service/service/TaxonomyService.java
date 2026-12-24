package com.example.catalog_service.service;

import com.example.catalog_service.dto.CategoryRequest;
import com.example.catalog_service.dto.CategoryResponse;
import com.example.catalog_service.dto.SubcategoryRequest;
import com.example.catalog_service.dto.SubcategoryResponse;
import com.example.catalog_service.entity.Category;
import com.example.catalog_service.entity.Subcategory;
import com.example.catalog_service.exception.ApiException;
import com.example.catalog_service.repository.CategoryRepository;
import com.example.catalog_service.repository.ProductRepository;
import com.example.catalog_service.repository.SubcategoryRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Categories (parents) and their subcategories (children). */
@Service
@RequiredArgsConstructor
public class TaxonomyService {
    private final CategoryRepository categories;
    private final SubcategoryRepository subcategories;
    private final ProductRepository products;

    @Transactional(readOnly = true)
    public List<CategoryResponse> listCategories(boolean includeInactive) {
        List<Category> parents = includeInactive ? categories.findAllByOrderByDisplayOrderAscNameAsc()
                : categories.findAllByActiveTrueOrderByDisplayOrderAscNameAsc();
        Map<Long, List<SubcategoryResponse>> children = new LinkedHashMap<>();
        parents.forEach(parent -> children.put(parent.getId(), new ArrayList<>()));
        if (!parents.isEmpty()) {
            subcategories.findByCategory_IdInOrderByDisplayOrderAscNameAsc(children.keySet()).stream()
                    .filter(child -> includeInactive || child.isActive())
                    .forEach(child -> children.get(child.getCategory().getId()).add(SubcategoryResponse.from(child)));
        }
        return parents.stream().map(parent -> CategoryResponse.from(parent, children.get(parent.getId()))).toList();
    }

    @Transactional
    public CategoryResponse createCategory(CategoryRequest request) {
        String name = request.name().trim();
        requireFreeCategoryName(name, null);
        Category category = new Category();
        category.setName(name);
        category.setSlug(Slugs.unique(name, categories::existsBySlug));
        category.setDescription(request.description());
        category.setDisplayOrder(request.displayOrder() != null ? request.displayOrder()
                : categories.maxDisplayOrder() + 10);
        category.setActive(request.active() == null || request.active());
        return CategoryResponse.from(categories.save(category), List.of());
    }

    @Transactional
    public CategoryResponse updateCategory(Long id, CategoryRequest request) {
        Category category = findCategory(id);
        String name = request.name().trim();
        requireFreeCategoryName(name, id);
        category.setName(name);
        category.setDescription(request.description());
        if (request.displayOrder() != null) category.setDisplayOrder(request.displayOrder());
        if (request.active() != null) {
            if (!request.active()) requireDeactivatable(category);
            category.setActive(request.active());
        }
        return CategoryResponse.from(categories.save(category), childrenOf(id, true));
    }

    /**
     * A category cannot be switched off while it still holds active subcategories or products: reassign or
     * deactivate those first so nothing disappears from the shop by accident.
     */
    @Transactional
    public CategoryResponse deactivateCategory(Long id) {
        Category category = findCategory(id);
        requireDeactivatable(category);
        category.setActive(false);
        return CategoryResponse.from(categories.save(category), childrenOf(id, true));
    }

    @Transactional(readOnly = true)
    public List<SubcategoryResponse> listSubcategories(Long categoryId, boolean includeInactive) {
        findCategory(categoryId);
        return childrenOf(categoryId, includeInactive);
    }

    @Transactional
    public SubcategoryResponse createSubcategory(Long categoryId, SubcategoryRequest request) {
        Category category = findCategory(categoryId);
        if (!category.isActive()) {
            throw ApiException.conflict("Category is inactive");
        }
        String name = request.name().trim();
        requireFreeSubcategoryName(categoryId, name, null);
        Subcategory subcategory = new Subcategory();
        subcategory.setCategory(category);
        subcategory.setName(name);
        subcategory.setSlug(Slugs.unique(name, slug -> subcategories.existsByCategory_IdAndSlug(categoryId, slug)));
        subcategory.setDisplayOrder(request.displayOrder() != null ? request.displayOrder()
                : subcategories.maxDisplayOrder(categoryId) + 10);
        subcategory.setActive(request.active() == null || request.active());
        return SubcategoryResponse.from(subcategories.save(subcategory));
    }

    @Transactional
    public SubcategoryResponse updateSubcategory(Long id, SubcategoryRequest request) {
        Subcategory subcategory = findSubcategory(id);
        String name = request.name().trim();
        requireFreeSubcategoryName(subcategory.getCategory().getId(), name, id);
        subcategory.setName(name);
        if (request.displayOrder() != null) subcategory.setDisplayOrder(request.displayOrder());
        if (request.active() != null) {
            if (request.active() && !subcategory.getCategory().isActive()) {
                throw ApiException.conflict("Category is inactive");
            }
            subcategory.setActive(request.active());
        }
        return SubcategoryResponse.from(subcategories.save(subcategory));
    }

    @Transactional
    public SubcategoryResponse deactivateSubcategory(Long id) {
        Subcategory subcategory = findSubcategory(id);
        subcategory.setActive(false);
        return SubcategoryResponse.from(subcategories.save(subcategory));
    }

    /**
     * Deletes a category and its subcategories. Refused for the "Uncategorised" fallback and while live
     * products are filed under it (move or delete those first). Products that were already deleted from the
     * shop keep their row for order history, so they are moved to the fallback category.
     */
    @Transactional
    public void deleteCategory(Long id) {
        Category category = findCategory(id);
        Category fallback = categories.findFirstByDisplayOrderGreaterThanEqualOrderByIdAsc(FALLBACK_ORDER)
                .orElseThrow(() -> ApiException.conflict("The Uncategorised category is missing"));
        if (fallback.getId().equals(id)) {
            throw ApiException.conflict("The Uncategorised category is kept for products without a category");
        }
        long live = products.countByCategory_IdAndDeletedFalse(id);
        if (live > 0) {
            throw ApiException.conflict("Category still has " + live + " " + plural(live, "product", "products")
                    + "; move or delete them first");
        }
        products.moveDeletedToCategory(id, fallback.getId());
        subcategories.deleteAll(subcategories.findByCategory_IdOrderByDisplayOrderAscNameAsc(id));
        categories.delete(findCategory(id));
    }

    /** Deletes a subcategory. Refused while live products use it; deleted products just lose the link. */
    @Transactional
    public void deleteSubcategory(Long id) {
        findSubcategory(id);
        long live = products.countBySubcategory_IdAndDeletedFalse(id);
        if (live > 0) {
            throw ApiException.conflict("Subcategory still has " + live + " " + plural(live, "product", "products")
                    + "; move or delete them first");
        }
        products.unlinkDeletedFromSubcategory(id);
        subcategories.delete(findSubcategory(id));
    }

    private static final int FALLBACK_ORDER = 9999;

    private static String plural(long count, String one, String many) {
        return count == 1 ? one : many;
    }

    private void requireDeactivatable(Category category) {
        long activeChildren = subcategories.countByCategory_IdAndActiveTrue(category.getId());
        long productCount = products.countByCategory_IdAndDeletedFalse(category.getId());
        if (activeChildren > 0 || productCount > 0) {
            throw ApiException.conflict("Category still has " + activeChildren + " active "
                    + plural(activeChildren, "subcategory", "subcategories") + " and " + productCount + " "
                    + plural(productCount, "product", "products") + "; deactivate or reassign them first");
        }
    }

    private List<SubcategoryResponse> childrenOf(Long categoryId, boolean includeInactive) {
        return subcategories.findByCategory_IdOrderByDisplayOrderAscNameAsc(categoryId).stream()
                .filter(child -> includeInactive || child.isActive()).map(SubcategoryResponse::from).toList();
    }

    private Category findCategory(Long id) {
        return categories.findById(id).orElseThrow(() -> ApiException.notFound("Category not found"));
    }

    private Subcategory findSubcategory(Long id) {
        return subcategories.findById(id).orElseThrow(() -> ApiException.notFound("Subcategory not found"));
    }

    private void requireFreeCategoryName(String name, Long selfId) {
        categories.findByNameIgnoreCase(name).filter(other -> !other.getId().equals(selfId)).ifPresent(other -> {
            throw ApiException.conflict("Category already exists", "name",
                    "A category with this name already exists");
        });
    }

    private void requireFreeSubcategoryName(Long categoryId, String name, Long selfId) {
        subcategories.findByCategory_IdAndNameIgnoreCase(categoryId, name)
                .filter(other -> !other.getId().equals(selfId)).ifPresent(other -> {
                    throw ApiException.conflict("Subcategory already exists", "name",
                            "This category already has a subcategory with this name");
                });
    }
}
