package com.example.payment_service.repository;

import com.example.payment_service.entity.Payment;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByIdempotencyKey(String key);
    Optional<Payment> findTopByOrderIdOrderByCreatedAtDesc(Long orderId);
    Optional<Payment> findByGatewayIntentId(String intentId);
}
