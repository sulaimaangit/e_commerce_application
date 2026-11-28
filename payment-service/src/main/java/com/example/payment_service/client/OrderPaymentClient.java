package com.example.payment_service.client;

public interface OrderPaymentClient {
    void applyResult(Long orderId, boolean succeeded, Long paymentId);
}
