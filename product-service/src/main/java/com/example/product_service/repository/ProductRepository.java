package com.example.product_service.repository;

import com.example.product_service.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {

    @Query("""
            select p from Product p
            where :search is null
               or lower(p.name) like lower(concat('%', :search, '%'))
               or lower(p.description) like lower(concat('%', :search, '%'))
               or lower(p.brand) like lower(concat('%', :search, '%'))
               or lower(p.category) like lower(concat('%', :search, '%'))
               or lower(p.subCategory) like lower(concat('%', :search, '%'))
            """)
    Page<Product> search(@Param("search") String search, Pageable pageable);
}
