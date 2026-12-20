package com.example.order_service.entity;

import java.util.Locale;

public enum PaymentMethod {
    CARD, UPI, CASH_ON_DELIVERY, NET_BANKING, UNKNOWN;

    /** Missing means a client that predates payment methods (card-only); unrecognised values become UNKNOWN. */
    public static PaymentMethod fromRequest(String value) {
        if (value == null || value.isBlank()) return CARD;
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return UNKNOWN;
        }
    }
}
