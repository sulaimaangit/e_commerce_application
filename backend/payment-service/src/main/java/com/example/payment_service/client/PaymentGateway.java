package com.example.payment_service.client;

import java.math.BigDecimal;

public interface PaymentGateway {
    GatewayIntent createIntent(Long orderId, BigDecimal amount, String currency, String idempotencyKey);
    String refund(String intentId, String idempotencyKey);
    void cancel(String intentId, String idempotencyKey);
}
