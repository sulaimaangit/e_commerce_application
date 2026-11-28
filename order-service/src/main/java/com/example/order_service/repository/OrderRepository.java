package com.example.order_service.repository;

import com.example.order_service.entity.CustomerOrder;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<CustomerOrder, Long> {
    @EntityGraph(attributePaths = "items")
    Page<CustomerOrder> findAllByOwnerEmailOrderByCreatedAtDesc(String ownerEmail, Pageable pageable);

    @EntityGraph(attributePaths = "items")
    Optional<CustomerOrder> findWithItemsByIdAndOwnerEmail(Long id, String ownerEmail);

    @EntityGraph(attributePaths = "items")
    Optional<CustomerOrder> findWithItemsById(Long id);

    @EntityGraph(attributePaths = "items")
    Page<CustomerOrder> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
