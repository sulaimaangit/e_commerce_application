package com.example.catalog_service.repository;

import com.example.catalog_service.entity.InventoryReservation;
import jakarta.persistence.LockModeType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<InventoryReservation> findAllByOrderIdOrderByProductId(Long orderId);
}
