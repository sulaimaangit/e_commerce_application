package com.example.order_service.payment.dto;

import java.util.Map;

public record StripeEvent(String id, String type, Data data) {
    public record Data(StripeObject object) { }
    public record StripeObject(String id, Map<String, String> metadata) { }
}
