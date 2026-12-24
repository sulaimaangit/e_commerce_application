package com.example.order_service.payment.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "payments") @Getter @Setter
public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    /** So "paid" and "cancelled" arriving together cannot overwrite each other: the second one starts again. */
    @Version @Column(nullable = false) private long version;
    @Column(name = "order_id", nullable = false) private Long orderId;
    @Column(name = "owner_email", nullable = false, length = 320) private String ownerEmail;
    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal amount;
    @Column(nullable = false, length = 3) private String currency;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private PaymentStatus status;
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 128) private String idempotencyKey;
    @Column(name = "gateway_intent_id", nullable = false, unique = true, length = 100) private String gatewayIntentId;
    @Column(name = "client_secret") private String clientSecret;
    @Enumerated(EnumType.STRING) @Column(name = "payment_method", nullable = false, length = 20)
    private PaymentMethod paymentMethod = PaymentMethod.CARD;
    @Column(nullable = false, length = 20) private String provider = "unknown";
    @Column(name = "paid_at") private Instant paidAt;
    @Column(name = "refund_status", nullable = false, length = 20) private String refundStatus = "NONE";
    @Column(name = "refund_amount", precision = 12, scale = 2) private BigDecimal refundAmount;
    @Column(name = "refund_reference", length = 100) private String refundReference;
    @Column(name = "refunded_at") private Instant refundedAt;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @PrePersist void onCreate() { createdAt = updatedAt = Instant.now(); }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
}
