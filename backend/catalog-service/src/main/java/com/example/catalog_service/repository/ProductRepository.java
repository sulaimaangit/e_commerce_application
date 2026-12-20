package com.example.catalog_service.repository;

import com.example.catalog_service.entity.Product;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {
    Optional<Product> findByIdAndDeletedFalse(Long id);

    boolean existsByIdAndDeletedFalse(Long id);

    @Query("""
            select p from Product p
            where p.deleted = false
              and (:search is null or :search = '' or lower(p.name) like lower(concat('%', :search, '%'))
                   or lower(p.description) like lower(concat('%', :search, '%'))
                   or lower(p.brand) like lower(concat('%', :search, '%'))
                   or lower(p.category) like lower(concat('%', :search, '%')))
            """)
    Page<Product> search(@Param("search") String search, Pageable pageable);
}
