package com.example.order_service.payment.repository;

import com.example.order_service.payment.entity.Payment;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByIdempotencyKey(String key);
    Optional<Payment> findTopByOrderIdOrderByCreatedAtDesc(Long orderId);
    Optional<Payment> findByGatewayIntentId(String intentId);
}
