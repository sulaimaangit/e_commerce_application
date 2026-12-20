package com.example.catalog_service.service;

import com.example.catalog_service.dto.ProductFacets;
import com.example.catalog_service.dto.ProductFilter;
import com.example.catalog_service.dto.ProductResponse;
import com.example.catalog_service.entity.Inventory;
import com.example.catalog_service.entity.Product;
import com.example.catalog_service.exception.ApiException;
import com.example.catalog_service.repository.InventoryRepository;
import com.example.catalog_service.repository.ProductRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductSearchService {
    private static final List<String> LEGACY_SORTS = List.of("id", "name", "price", "brand", "category");

    private final ProductRepository products;
    private final InventoryRepository inventories;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public Page<ProductResponse> search(ProductFilter filter, String sort, String sortBy, String direction,
            int page, int size) {
        validate(filter);
        if (size < 1 || size > 100) {
            throw ApiException.invalid("size must be between 1 and 100", "size", "must be between 1 and 100");
        }
        Pageable pageable = PageRequest.of(Math.max(page, 0), size, sortFor(sort, sortBy, direction));
        Page<Product> found = products.findAll(ProductSpecifications.of(filter), pageable);
        Map<Long, Integer> stock = inventories.findAllById(found.getContent().stream().map(Product::getId).toList())
                .stream().collect(Collectors.toMap(Inventory::getProductId, Inventory::getAvailableQuantity));
        return found.map(product -> ProductResponse.from(product, stock.getOrDefault(product.getId(), 0)));
    }

    @Transactional(readOnly = true)
    public ProductFacets facets(ProductFilter filter) {
        validate(filter);
        var brands = counts(filter, "brand", ProductSpecifications.Skip.BRAND);
        var categories = counts(filter, "category", ProductSpecifications.Skip.CATEGORY,
                ProductSpecifications.Skip.SUBCATEGORY);
        var subcategories = subcategoryCounts(filter);
        BigDecimal[] range = priceRange(filter);
        return new ProductFacets(brands, categories, subcategories, range[0], range[1]);
    }

    private List<ProductFacets.Facet> counts(ProductFilter filter, String association,
            ProductSpecifications.Skip... skip) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Product> root = query.from(Product.class);
        var joined = root.join(association);
        query.multiselect(joined.get("id"), joined.get("name"), cb.count(root))
                .where(ProductSpecifications.of(filter, skip).toPredicate(root, query, cb))
                .groupBy(joined.get("id"), joined.get("name"));
        return entityManager.createQuery(query).getResultList().stream()
                .map(row -> new ProductFacets.Facet(row.get(0, Long.class), row.get(1, String.class),
                        row.get(2, Long.class)))
                .sorted(Comparator.comparing(ProductFacets.Facet::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private List<ProductFacets.SubcategoryFacet> subcategoryCounts(ProductFilter filter) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Product> root = query.from(Product.class);
        var sub = root.join("subcategory");
        query.multiselect(sub.get("id"), sub.get("category").get("id"), sub.get("name"), cb.count(root))
                .where(ProductSpecifications.of(filter, ProductSpecifications.Skip.SUBCATEGORY)
                        .toPredicate(root, query, cb))
                .groupBy(sub.get("id"), sub.get("category").get("id"), sub.get("name"));
        return entityManager.createQuery(query).getResultList().stream()
                .map(row -> new ProductFacets.SubcategoryFacet(row.get(0, Long.class), row.get(1, Long.class),
                        row.get(2, String.class), row.get(3, Long.class)))
                .sorted(Comparator.comparing(ProductFacets.SubcategoryFacet::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private BigDecimal[] priceRange(ProductFilter filter) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Product> root = query.from(Product.class);
        query.multiselect(cb.min(root.<BigDecimal>get("price")), cb.max(root.<BigDecimal>get("price")))
                .where(ProductSpecifications.of(filter, ProductSpecifications.Skip.PRICE)
                        .toPredicate(root, query, cb));
        Tuple row = entityManager.createQuery(query).getSingleResult();
        return new BigDecimal[] {row.get(0, BigDecimal.class), row.get(1, BigDecimal.class)};
    }

    private void validate(ProductFilter filter) {
        if (filter.minPrice() != null && filter.minPrice().signum() < 0) {
            throw ApiException.invalid("minPrice must not be negative", "minPrice", "must not be negative");
        }
        if (filter.minPrice() != null && filter.maxPrice() != null && filter.minPrice().compareTo(filter.maxPrice()) > 0) {
            throw ApiException.invalid("minPrice must not exceed maxPrice", "minPrice",
                    "must not exceed maxPrice");
        }
    }

    private Sort sortFor(String sort, String sortBy, String direction) {
        if (sort != null && !sort.isBlank()) {
            return switch (sort) {
                case "price_asc" -> Sort.by(Sort.Order.asc("price"), Sort.Order.asc("id"));
                case "price_desc" -> Sort.by(Sort.Order.desc("price"), Sort.Order.asc("id"));
                case "newest" -> Sort.by(Sort.Order.desc("id"));
                case "name" -> Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"));
                default -> throw ApiException.invalid("Unknown sort '" + sort + "'", "sort",
                        "must be one of price_asc, price_desc, newest, name");
            };
        }
        String property = LEGACY_SORTS.contains(sortBy) ? sortBy : "id";
        property = switch (property) {
            case "brand" -> "brand.name";
            case "category" -> "category.name";
            default -> property;
        };
        Sort.Direction order = "desc".equalsIgnoreCase(direction) ? Sort.Direction.DESC : Sort.Direction.ASC;
        return Sort.by(order, property);
    }
}
