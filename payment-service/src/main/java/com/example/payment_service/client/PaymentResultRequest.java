package com.example.payment_service.client;

public record PaymentResultRequest(boolean succeeded, Long paymentId) { }
