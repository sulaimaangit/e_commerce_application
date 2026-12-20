package com.example.catalog_service.repository;

import com.example.catalog_service.entity.Subcategory;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubcategoryRepository extends JpaRepository<Subcategory, Long> {
    List<Subcategory> findByCategory_IdOrderByDisplayOrderAscNameAsc(Long categoryId);

    List<Subcategory> findByCategory_IdInOrderByDisplayOrderAscNameAsc(Collection<Long> categoryIds);

    Optional<Subcategory> findByCategory_IdAndNameIgnoreCase(Long categoryId, String name);

    boolean existsByCategory_IdAndSlug(Long categoryId, String slug);

    long countByCategory_IdAndActiveTrue(Long categoryId);

    @Query("select coalesce(max(s.displayOrder), 0) from Subcategory s where s.category.id = :categoryId")
    int maxDisplayOrder(@Param("categoryId") Long categoryId);
}
