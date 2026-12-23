package com.example.order_service.payment.client;

import java.math.BigDecimal;

public interface PaymentGateway {
    GatewayIntent createIntent(Long orderId, BigDecimal amount, String currency, String idempotencyKey);
    /** Short provider name stored with each payment ("stripe", "stub"). */
    default String name() {
        return "unknown";
    }

    String refund(String intentId, String idempotencyKey);
    void cancel(String intentId, String idempotencyKey);
}
