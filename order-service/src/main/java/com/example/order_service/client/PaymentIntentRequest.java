package com.example.order_service.client;

import java.math.BigDecimal;

public record PaymentIntentRequest(Long orderId, String ownerEmail, BigDecimal amount, String currency,
        String idempotencyKey) { }
