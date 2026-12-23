package com.example.catalog_service.controller;

import com.example.catalog_service.dto.ProductFacets;
import com.example.catalog_service.dto.ProductFilter;
import com.example.catalog_service.dto.ProductPage;
import com.example.catalog_service.dto.ProductRequest;
import com.example.catalog_service.dto.ProductResponse;
import com.example.catalog_service.dto.StockResponse;
import com.example.catalog_service.service.CatalogService;
import com.example.catalog_service.service.ProductSearchService;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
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
public class CatalogController {
    private final CatalogService catalogService;
    private final ProductSearchService searchService;

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse createProduct(@Valid @RequestBody ProductRequest request) {
        return catalogService.createProduct(request);
    }

    @PutMapping("/products/{id}")
    public ProductResponse updateProduct(@PathVariable Long id, @Valid @RequestBody ProductRequest request) {
        return catalogService.updateProduct(id, request);
    }

    @DeleteMapping("/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProduct(@PathVariable Long id) {
        catalogService.deleteProduct(id);
    }

    @GetMapping("/products/{id}")
    public ProductResponse product(@PathVariable Long id) {
        return catalogService.findProduct(id);
    }

    /** {@code q} is the search text ({@code search} is the older name for it); {@code sort} supersedes sortBy/direction. */
    @GetMapping("/products")
    public ProductPage products(@RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long subcategoryId,
            @RequestParam(required = false) List<Long> brandId,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Boolean inStock,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String direction) {
        ProductFilter filter = new ProductFilter(categoryId, subcategoryId, brandId, minPrice, maxPrice, inStock,
                q != null ? q : search);
        return ProductPage.from(searchService.search(filter, sort, sortBy, direction, page, size));
    }

    /** Counts per brand, category and subcategory for the same filters {@code /products} accepts. */
    @GetMapping("/products/facets")
    public ProductFacets facets(@RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long subcategoryId,
            @RequestParam(required = false) List<Long> brandId,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Boolean inStock,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String search) {
        return searchService.facets(new ProductFilter(categoryId, subcategoryId, brandId, minPrice, maxPrice,
                inStock, q != null ? q : search));
    }

    @GetMapping("/inventory/stock/{productId}")
    public StockResponse stock(@PathVariable Long productId) {
        return catalogService.stock(productId);
    }
}
