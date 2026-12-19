package com.example.payment_service.idempotency;

public record StoredIdempotencyRecord(String requestHash, String status, Integer responseStatus,
        String responseBody) {
}
