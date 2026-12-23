package com.example.order_service.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "payment_webhook_events") @Getter @Setter
public class PaymentWebhookEvent {
    @Id @Column(name = "event_id", length = 100) private String eventId;
    @Column(name = "processed_at", nullable = false) private Instant processedAt;
}
