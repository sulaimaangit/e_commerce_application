package com.example.payment_service.client;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

@HttpExchange(accept = "application/json", contentType = "application/json")
public interface OrderPaymentHttpClient {
    @PostExchange("/api/internal/orders/{orderId}/payment-result")
    void applyResult(@PathVariable Long orderId, @RequestBody PaymentResultRequest result);
}
