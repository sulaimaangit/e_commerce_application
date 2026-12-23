package com.example.order_service.payment.repository;

import com.example.order_service.payment.entity.PaymentWebhookEvent;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentWebhookEventRepository extends JpaRepository<PaymentWebhookEvent, String> {
    @Modifying
    @Query(value = """
            INSERT INTO payment_webhook_events (event_id, processed_at)
            VALUES (:eventId, :processedAt)
            ON CONFLICT (event_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfNotProcessed(@Param("eventId") String eventId, @Param("processedAt") Instant processedAt);
}
