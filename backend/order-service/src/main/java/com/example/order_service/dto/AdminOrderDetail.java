package com.example.order_service.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** One composed view for the admin order page. */
public record AdminOrderDetail(Long id, String orderNumber, String status, Instant createdAt, Instant updatedAt,
        Customer customer, Shipping shipping, List<Item> items, Totals totals, Payment payment,
        List<TimelineEntry> timeline, List<String> allowedTransitions, boolean canCancel) {

    public record Customer(String name, String email) { }

    public record Shipping(String recipientName, String phone, String line1, String line2, String city,
            String state, String postalCode, String country) { }

    /** Catalog fields are null when the product can no longer be looked up; the stored name always remains. */
    public record Item(Long productId, String name, String imageUrl, String brand, String category,
            String subcategory, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) { }

    public record Totals(String currency, BigDecimal subtotal, BigDecimal discount, BigDecimal tax,
            BigDecimal shipping, BigDecimal grandTotal) { }

    public record Payment(boolean available, String message, Long paymentId, String method, String provider,
            String reference, String status, Instant paidAt, String refundStatus, BigDecimal refundAmount,
            Instant refundedAt) { }

    public record TimelineEntry(String from, String to, Instant at, String by, String note) { }
}
