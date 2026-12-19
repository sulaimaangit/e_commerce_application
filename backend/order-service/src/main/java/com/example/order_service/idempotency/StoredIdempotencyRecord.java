package com.example.order_service.idempotency;

public record StoredIdempotencyRecord(String requestHash, String status, Integer responseStatus,
        String responseBody) {
}
