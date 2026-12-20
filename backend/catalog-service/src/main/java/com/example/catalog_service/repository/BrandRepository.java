package com.example.catalog_service.repository;

import com.example.catalog_service.entity.Brand;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BrandRepository extends JpaRepository<Brand, Long> {
    Optional<Brand> findByNameIgnoreCase(String name);

    boolean existsBySlug(String slug);

    List<Brand> findAllByOrderByNameAsc();

    List<Brand> findAllByActiveTrueOrderByNameAsc();
}
