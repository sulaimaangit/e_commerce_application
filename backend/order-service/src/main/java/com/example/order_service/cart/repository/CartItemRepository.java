package com.example.order_service.cart.repository;

import com.example.order_service.cart.entity.CartItem;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {
    List<CartItem> findAllByOwnerEmailOrderByIdAsc(String ownerEmail);
    void deleteAllByOwnerEmail(String ownerEmail);
    Optional<CartItem> findByOwnerEmailAndProductId(String ownerEmail, Long productId);
}
