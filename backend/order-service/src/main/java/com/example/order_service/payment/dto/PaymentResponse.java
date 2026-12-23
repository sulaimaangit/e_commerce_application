package com.example.order_service.payment.dto;

import com.example.order_service.payment.entity.Payment;
import java.math.BigDecimal;
import java.time.Instant;

/** The trailing fields are additive: method, provider, paid time and refund details. */
public record PaymentResponse(Long id, Long orderId, BigDecimal amount, String currency, String status,
        String gatewayIntentId, String clientSecret, Instant createdAt, String paymentMethod, String provider,
        Instant paidAt, String refundStatus, BigDecimal refundAmount, Instant refundedAt) {
    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getId(), p.getOrderId(), p.getAmount(), p.getCurrency(), p.getStatus().name(),
                p.getGatewayIntentId(), p.getClientSecret(), p.getCreatedAt(), p.getPaymentMethod().name(),
                p.getProvider(), p.getPaidAt(), p.getRefundStatus(), p.getRefundAmount(), p.getRefundedAt());
    }
}
