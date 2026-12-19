package com.example.payment_service.service;

import com.example.payment_service.dto.PaymentCreateRequest;
import com.example.payment_service.dto.PaymentResponse;

public interface PaymentService {
    PaymentResponse createIntent(PaymentCreateRequest request);
    PaymentResponse getForOwner(Long orderId, String ownerEmail);
    PaymentResponse refund(Long orderId);
    void cancel(Long paymentId);
    void cancelOrRefund(Long paymentId);
    void handleWebhook(String payload, String signature);
}
