package com.example.ecommerce.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class SagaEvents {
    private SagaEvents() {
    }

    public record LineItem(Long productId, int quantity) {
    }

    public record ProductCreated(Long productId, int initialStock) {
    }

    public record OrderPlaced(Long orderId, String ownerEmail, BigDecimal amount, String currency,
                              String paymentAttemptKey, List<LineItem> items) {
    }

    public record OrderUpdated(Long orderId, String ownerEmail, BigDecimal amount, String currency,
                               String paymentAttemptKey, Long previousPaymentId, List<LineItem> items) {
    }

    public record OrderCancelled(Long orderId, Long paymentId) {
    }

    public record OrderStatusChanged(Long orderId, String status, String ownerEmail) {
        public OrderStatusChanged(Long orderId, String status) {
            this(orderId, status, null);
        }
    }

    public record InventoryReserved(Long orderId) {
    }

    public record InventoryReservationFailed(Long orderId, String reason) {
    }

    /** {@code paymentMethod} is additive: CARD, UPI, CASH_ON_DELIVERY or NET_BANKING; null from older publishers. */
    public record PaymentIntentRequested(Long orderId, String ownerEmail, BigDecimal amount, String currency,
                                         String idempotencyKey, String paymentMethod) {
        public PaymentIntentRequested(Long orderId, String ownerEmail, BigDecimal amount, String currency,
                                      String idempotencyKey) {
            this(orderId, ownerEmail, amount, currency, idempotencyKey, null);
        }
    }

    public record PaymentIntentCreated(Long orderId, Long paymentId, String idempotencyKey,
                                       String gatewayIntentId, String clientSecret, String paymentMethod,
                                       String provider) {
        public PaymentIntentCreated(Long orderId, Long paymentId, String idempotencyKey,
                                    String gatewayIntentId, String clientSecret) {
            this(orderId, paymentId, idempotencyKey, gatewayIntentId, clientSecret, null, null);
        }
    }

    public record PaymentIntentFailed(Long orderId, String reason) {
    }

    public record PaymentCancellationRequested(Long orderId, Long paymentId) {
    }

    public record PaymentSucceeded(Long orderId, Long paymentId, String ownerEmail, String paymentMethod,
                                   Instant paidAt) {
        public PaymentSucceeded(Long orderId, Long paymentId, String ownerEmail) {
            this(orderId, paymentId, ownerEmail, null, null);
        }
    }

    public record PaymentFailed(Long orderId, Long paymentId, String paymentMethod) {
        public PaymentFailed(Long orderId, Long paymentId) {
            this(orderId, paymentId, null);
        }
    }

    public record PaymentCancelled(Long orderId, Long paymentId) {
    }

    public record PaymentRefunded(Long orderId, Long paymentId, BigDecimal amount, Instant refundedAt) {
        public PaymentRefunded(Long orderId, Long paymentId) {
            this(orderId, paymentId, null, null);
        }
    }

    /**
     * An admin changed a product's on-hand stock. {@code type} is RESTOCK, ADJUSTMENT or WRITE_OFF;
     * {@code onHandDelta} is signed; {@code actor} is the admin's email.
     */
    public record InventoryAdjusted(Long productId, String type, int onHandDelta, int onHandAfter,
                                    int reservedQuantity, String reason, String actor, Instant at) {
    }
}
