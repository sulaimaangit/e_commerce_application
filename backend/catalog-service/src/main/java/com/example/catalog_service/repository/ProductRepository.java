package com.example.catalog_service.repository;

import com.example.catalog_service.entity.Product;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {
    @EntityGraph(attributePaths = {"brand", "category", "subcategory"})
    Optional<Product> findByIdAndDeletedFalse(Long id);

    boolean existsByIdAndDeletedFalse(Long id);

    long countByCategory_IdAndDeletedFalse(Long categoryId);

    long countBySubcategory_IdAndDeletedFalse(Long subcategoryId);

    /** Deleted products keep their row (orders and stock history point at it); unlink them from a removed subcategory. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Product p set p.subcategory = null where p.subcategory.id = :subcategoryId and p.deleted = true")
    int unlinkDeletedFromSubcategory(@Param("subcategoryId") Long subcategoryId);

    /** Moves deleted products out of a category that is being removed, onto the fallback category. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Product p set p.category.id = :fallbackId, p.subcategory = null"
            + " where p.category.id = :categoryId and p.deleted = true")
    int moveDeletedToCategory(@Param("categoryId") Long categoryId, @Param("fallbackId") Long fallbackId);

    @Override
    @EntityGraph(attributePaths = {"brand", "category", "subcategory"})
    Page<Product> findAll(Specification<Product> specification, Pageable pageable);
}
