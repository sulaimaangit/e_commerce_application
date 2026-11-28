package com.example.product_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "products")
@Getter
@Setter
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "brand", nullable = false, length = 100)
    private String brand;

    @Column(name = "category", nullable = false, length = 100)
    private String category;

    @Column(name = "sub_category", nullable = false, length = 100)
    private String subCategory;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(name = "total_quantity", nullable = false)
    private Integer stockQuantity;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "image_url", length = 2048)
    private String imageUrl;

    @Column(name = "created_date", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_modified_date", nullable = false)
    private Instant lastModifiedDate;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        lastModifiedDate = now;
    }

    @PreUpdate
    void onUpdate() {
        lastModifiedDate = Instant.now();
    }

}
