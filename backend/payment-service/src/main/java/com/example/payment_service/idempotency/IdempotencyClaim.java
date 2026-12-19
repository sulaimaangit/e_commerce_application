package com.example.payment_service.idempotency;

public record IdempotencyClaim(Integer responseStatus, String responseBody) {
    public boolean completed() {
        return responseStatus != null;
    }
}
