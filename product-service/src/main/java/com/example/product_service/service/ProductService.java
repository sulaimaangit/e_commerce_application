package com.example.product_service.service;

import com.example.product_service.dto.ProductRequest;
import com.example.product_service.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ProductService {

    Page<Product> search(String query, Pageable pageable);

    Product findById(Long id);

    Product create(ProductRequest request);

    Product update(Long id, ProductRequest request);

    void delete(Long id);
}
