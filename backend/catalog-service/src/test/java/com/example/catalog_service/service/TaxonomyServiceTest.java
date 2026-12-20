package com.example.catalog_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.catalog_service.dto.BrandRequest;
import com.example.catalog_service.dto.CategoryRequest;
import com.example.catalog_service.dto.SubcategoryRequest;
import com.example.catalog_service.entity.Brand;
import com.example.catalog_service.entity.Category;
import com.example.catalog_service.entity.Subcategory;
import com.example.catalog_service.exception.ApiException;
import com.example.catalog_service.repository.BrandRepository;
import com.example.catalog_service.repository.CategoryRepository;
import com.example.catalog_service.repository.ProductRepository;
import com.example.catalog_service.repository.SubcategoryRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TaxonomyServiceTest {
    @Mock CategoryRepository categories;
    @Mock SubcategoryRepository subcategories;
    @Mock ProductRepository products;
    @Mock BrandRepository brands;
    @InjectMocks TaxonomyService taxonomy;

    private static Category category(Long id, String name) {
        Category category = new Category();
        category.setId(id);
        category.setName(name);
        category.setActive(true);
        return category;
    }

    private static Subcategory subcategory(Long id, Category parent, String name) {
        Subcategory subcategory = new Subcategory();
        subcategory.setId(id);
        subcategory.setCategory(parent);
        subcategory.setName(name);
        subcategory.setActive(true);
        return subcategory;
    }

    @Test
    void duplicateCategoryNameIgnoringCaseIsAConflictOnTheNameField() {
        when(categories.findByNameIgnoreCase("ram")).thenReturn(Optional.of(category(1L, "RAM")));

        assertThatThrownBy(() -> taxonomy.createCategory(new CategoryRequest(" ram ", null, null, null)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.status().value()).isEqualTo(409);
                    assertThat(error.fieldErrors()).extracting("field").containsExactly("name");
                });
        verify(categories, never()).save(any());
    }

    @Test
    void renamingACategoryToItsOwnNameIsNotAConflict() {
        Category ram = category(1L, "RAM");
        when(categories.findById(1L)).thenReturn(Optional.of(ram));
        when(categories.findByNameIgnoreCase("Ram")).thenReturn(Optional.of(ram));
        when(categories.save(ram)).thenReturn(ram);

        assertThat(taxonomy.updateCategory(1L, new CategoryRequest("Ram", null, null, null)).name())
                .isEqualTo("Ram");
    }

    @Test
    void subcategoryNamesAreUniqueOnlyWithinTheirOwnCategory() {
        Category storage = category(1L, "Storage");
        Category gpu = category(2L, "GPU");
        when(categories.findById(2L)).thenReturn(Optional.of(gpu));
        when(subcategories.findByCategory_IdAndNameIgnoreCase(2L, "Intel")).thenReturn(Optional.empty());
        when(subcategories.save(any(Subcategory.class))).thenAnswer(call -> call.getArgument(0));
        // "Intel" already exists under another category (CPU); it must not block creating it under GPU.

        assertThat(taxonomy.createSubcategory(2L, new SubcategoryRequest("Intel", null, null)).name())
                .isEqualTo("Intel");

        when(categories.findById(1L)).thenReturn(Optional.of(storage));
        when(subcategories.findByCategory_IdAndNameIgnoreCase(1L, "nvme ssd"))
                .thenReturn(Optional.of(subcategory(5L, storage, "NVMe SSD")));
        assertThatThrownBy(() -> taxonomy.createSubcategory(1L, new SubcategoryRequest("nvme ssd", null, null)))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.status().value()).isEqualTo(409));
    }

    @Test
    void cannotAddASubcategoryToAnInactiveCategory() {
        Category retired = category(3L, "Old");
        retired.setActive(false);
        when(categories.findById(3L)).thenReturn(Optional.of(retired));

        assertThatThrownBy(() -> taxonomy.createSubcategory(3L, new SubcategoryRequest("X", null, null)))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.status().value()).isEqualTo(409));
    }

    @Test
    void categoryWithActiveSubcategoriesOrProductsCannotBeDeactivated() {
        Category ram = category(1L, "RAM");
        when(categories.findById(1L)).thenReturn(Optional.of(ram));

        when(subcategories.countByCategory_IdAndActiveTrue(1L)).thenReturn(2L);
        when(products.countByCategory_IdAndDeletedFalse(1L)).thenReturn(0L);
        assertThatThrownBy(() -> taxonomy.deactivateCategory(1L)).isInstanceOf(ApiException.class)
                .hasMessageContaining("2 active subcategories");

        when(subcategories.countByCategory_IdAndActiveTrue(1L)).thenReturn(0L);
        when(products.countByCategory_IdAndDeletedFalse(1L)).thenReturn(4L);
        assertThatThrownBy(() -> taxonomy.deactivateCategory(1L)).isInstanceOf(ApiException.class)
                .hasMessageContaining("4 products");

        assertThat(ram.isActive()).isTrue();
        verify(categories, never()).save(any());
    }

    @Test
    void emptyCategoryCanBeDeactivatedAndDeactivatingViaPutFollowsTheSameRule() {
        Category empty = category(1L, "UPS");
        when(categories.findById(1L)).thenReturn(Optional.of(empty));
        when(categories.findByNameIgnoreCase("UPS")).thenReturn(Optional.of(empty));
        when(subcategories.countByCategory_IdAndActiveTrue(1L)).thenReturn(0L);
        when(products.countByCategory_IdAndDeletedFalse(1L)).thenReturn(0L);
        when(categories.save(empty)).thenReturn(empty);

        taxonomy.updateCategory(1L, new CategoryRequest("UPS", null, null, false));

        assertThat(empty.isActive()).isFalse();
    }

    @Test
    void brandNamesAreUniqueIgnoringCaseAndDeactivationIsASoftSwitch() {
        BrandService brandService = new BrandService(brands);
        Brand asus = new Brand();
        asus.setId(1L);
        asus.setName("ASUS");
        asus.setActive(true);
        when(brands.findByNameIgnoreCase("asus")).thenReturn(Optional.of(asus));
        assertThatThrownBy(() -> brandService.create(new BrandRequest("asus", null)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.status().value()).isEqualTo(409);
                    assertThat(error.fieldErrors()).extracting("field").containsExactly("name");
                });

        when(brands.findById(1L)).thenReturn(Optional.of(asus));
        when(brands.save(asus)).thenReturn(asus);
        assertThat(brandService.deactivate(1L).active()).isFalse();
        verify(brands, never()).delete(any());
    }
}
