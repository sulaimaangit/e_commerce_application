package com.example.payment_service.dto;

import com.example.payment_service.entity.Payment;
import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(Long id, Long orderId, BigDecimal amount, String currency, String status,
        String gatewayIntentId, String clientSecret, Instant createdAt) {
    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getId(), p.getOrderId(), p.getAmount(), p.getCurrency(), p.getStatus().name(),
                p.getGatewayIntentId(), p.getClientSecret(), p.getCreatedAt());
    }
}
