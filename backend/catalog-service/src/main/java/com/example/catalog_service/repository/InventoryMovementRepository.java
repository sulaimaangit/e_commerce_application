package com.example.catalog_service.repository;

import com.example.catalog_service.entity.InventoryMovement;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {
    List<InventoryMovement> findByProductIdOrderByCreatedAtDescIdDesc(Long productId, Pageable pageable);

    long countByProductId(Long productId);
}
