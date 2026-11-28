package com.example.order_service.client;

public record PaymentIntentResponse(Long id, Long orderId, String status, String gatewayIntentId,
        String clientSecret) { }
