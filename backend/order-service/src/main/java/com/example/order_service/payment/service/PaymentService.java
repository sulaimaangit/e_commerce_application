package com.example.order_service.payment.service;

import com.example.order_service.payment.dto.PaymentCreateRequest;
import com.example.order_service.payment.dto.PaymentResponse;
import com.example.order_service.idempotency.IdempotencyResponse;
import java.util.UUID;

public interface PaymentService {
    PaymentResponse createIntent(PaymentCreateRequest request);
    void createSagaIntent(PaymentCreateRequest request);
    IdempotencyResponse<PaymentResponse> createIntentIdempotent(PaymentCreateRequest request, UUID key);
    PaymentResponse getForOwner(Long orderId, String ownerEmail);
    PaymentResponse refund(Long orderId);
    void cancel(Long paymentId);
    void cancelOrRefund(Long paymentId);
    void handleWebhook(String payload, String signature);
    /** Stub provider only: completes the owner's unpaid payment as if the provider had confirmed it. */
    PaymentResponse simulateSuccess(Long orderId, String ownerEmail);
}
