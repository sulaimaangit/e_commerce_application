package com.example.catalog_service.service;

import com.example.catalog_service.dto.ProductFilter;
import com.example.catalog_service.entity.Inventory;
import com.example.catalog_service.entity.Product;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

final class ProductSpecifications {
    /** Which filters to leave out, so a facet can be counted without its own selection. */
    enum Skip { NONE, BRAND, CATEGORY, SUBCATEGORY, PRICE }

    private ProductSpecifications() { }

    static Specification<Product> of(ProductFilter filter, Skip... skipped) {
        List<Skip> skip = List.of(skipped);
        return (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(cb.isFalse(root.get("deleted")));
            if (filter.categoryId() != null && !skip.contains(Skip.CATEGORY)) {
                all.add(cb.equal(root.get("category").get("id"), filter.categoryId()));
            }
            if (filter.subcategoryId() != null && !skip.contains(Skip.SUBCATEGORY)) {
                all.add(cb.equal(root.get("subcategory").get("id"), filter.subcategoryId()));
            }
            if (!filter.brandIds().isEmpty() && !skip.contains(Skip.BRAND)) {
                all.add(root.get("brand").get("id").in(filter.brandIds()));
            }
            if (!skip.contains(Skip.PRICE)) {
                if (filter.minPrice() != null) all.add(cb.greaterThanOrEqualTo(root.get("price"), filter.minPrice()));
                if (filter.maxPrice() != null) all.add(cb.lessThanOrEqualTo(root.get("price"), filter.maxPrice()));
            }
            if (filter.inStock() != null) {
                Subquery<Integer> stocked = query.subquery(Integer.class);
                var inventory = stocked.from(Inventory.class);
                stocked.select(cb.literal(1)).where(cb.equal(inventory.get("productId"), root.get("id")),
                        cb.greaterThan(inventory.get("availableQuantity"), 0));
                // inStock=true keeps products with sellable stock; inStock=false keeps the sold-out ones.
                all.add(filter.inStock() ? cb.exists(stocked) : cb.not(cb.exists(stocked)));
            }
            if (filter.query() != null) {
                String like = "%" + escape(filter.query().toLowerCase(Locale.ROOT)) + "%";
                var brand = root.join("brand", JoinType.LEFT);
                var category = root.join("category", JoinType.LEFT);
                var subcategory = root.join("subcategory", JoinType.LEFT);
                all.add(cb.or(
                        cb.like(cb.lower(root.get("name")), like, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.<String>get("description"), "")), like, '\\'),
                        cb.like(cb.lower(brand.get("name")), like, '\\'),
                        cb.like(cb.lower(category.get("name")), like, '\\'),
                        cb.like(cb.lower(cb.coalesce(subcategory.<String>get("name"), "")), like, '\\')));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
