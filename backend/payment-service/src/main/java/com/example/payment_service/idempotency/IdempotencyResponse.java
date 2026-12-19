package com.example.payment_service.idempotency;

public record IdempotencyResponse<T>(int status, T body) {
}
