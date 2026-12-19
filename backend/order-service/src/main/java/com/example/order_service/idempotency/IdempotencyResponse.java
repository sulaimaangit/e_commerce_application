package com.example.order_service.idempotency;

public record IdempotencyResponse<T>(int status, T body) {
}
