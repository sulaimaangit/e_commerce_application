package com.example.catalog_service.repository;

import com.example.catalog_service.entity.Product;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {
    @EntityGraph(attributePaths = {"brand", "category", "subcategory"})
    Optional<Product> findByIdAndDeletedFalse(Long id);

    boolean existsByIdAndDeletedFalse(Long id);

    long countByCategory_IdAndDeletedFalse(Long categoryId);

    @Override
    @EntityGraph(attributePaths = {"brand", "category", "subcategory"})
    Page<Product> findAll(Specification<Product> specification, Pageable pageable);
}
