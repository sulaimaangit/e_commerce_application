package com.example.order_service.idempotency;

public record IdempotencyClaim(Integer responseStatus, String responseBody) {
    public boolean completed() {
        return responseStatus != null;
    }
}
