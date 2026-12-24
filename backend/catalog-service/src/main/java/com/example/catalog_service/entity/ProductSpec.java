package com.example.catalog_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One row of a product's specifications table, such as "Cores" / "6". */
@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class ProductSpec {
    @Column(nullable = false, length = 80)
    private String label;

    @Column(nullable = false, length = 300)
    private String value;
}
