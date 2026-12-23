package com.example.order_service.payment.entity;

import java.util.Locale;

/** How the customer chose to pay. UNKNOWN only appears on legacy rows and unrecognised values. */
public enum PaymentMethod {
    CARD, UPI, CASH_ON_DELIVERY, NET_BANKING, UNKNOWN;

    /** Missing means the caller predates payment methods, which were card-only. */
    public static PaymentMethod fromRequest(String value) {
        if (value == null || value.isBlank()) return CARD;
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return UNKNOWN;
        }
    }
}
