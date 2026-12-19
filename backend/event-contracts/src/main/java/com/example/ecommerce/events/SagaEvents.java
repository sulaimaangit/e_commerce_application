package com.example.ecommerce.events;

import java.math.BigDecimal;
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

    public record PaymentIntentRequested(Long orderId, String ownerEmail, BigDecimal amount, String currency,
                                         String idempotencyKey) {
    }

    public record PaymentIntentCreated(Long orderId, Long paymentId, String idempotencyKey,
                                       String gatewayIntentId, String clientSecret) {
    }

    public record PaymentIntentFailed(Long orderId, String reason) {
    }

    public record PaymentCancellationRequested(Long orderId, Long paymentId) {
    }

    public record PaymentSucceeded(Long orderId, Long paymentId, String ownerEmail) {
    }

    public record PaymentFailed(Long orderId, Long paymentId) {
    }

    public record PaymentCancelled(Long orderId, Long paymentId) {
    }

    public record PaymentRefunded(Long orderId, Long paymentId) {
    }
}
