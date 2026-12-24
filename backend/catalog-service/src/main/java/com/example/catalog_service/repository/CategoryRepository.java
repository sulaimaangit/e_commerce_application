package com.example.catalog_service.repository;

import com.example.catalog_service.entity.Category;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    Optional<Category> findByNameIgnoreCase(String name);

    boolean existsBySlug(String slug);

    List<Category> findAllByOrderByDisplayOrderAscNameAsc();

    List<Category> findAllByActiveTrueOrderByDisplayOrderAscNameAsc();

    @Query("select coalesce(max(c.displayOrder), 0) from Category c where c.displayOrder < 9999")
    int maxDisplayOrder();

    /** The "Uncategorised" fallback sorts last with display order 9999 (seeded in V7). */
    Optional<Category> findFirstByDisplayOrderGreaterThanEqualOrderByIdAsc(int displayOrder);
}
