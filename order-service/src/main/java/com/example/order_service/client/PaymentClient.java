package com.example.order_service.client;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

@HttpExchange(accept = "application/json", contentType = "application/json")
public interface PaymentClient {
    @PostExchange("/api/payments/internal/intents")
    PaymentIntentResponse createIntent(@RequestBody PaymentIntentRequest request);
    @PostExchange("/api/payments/internal/orders/{orderId}/refund")
    void refund(@PathVariable Long orderId);
    @PostExchange("/api/payments/internal/{paymentId}/cancel")
    void cancel(@PathVariable Long paymentId);
}
