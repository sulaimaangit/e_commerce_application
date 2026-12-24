package com.example.order_service.dto;

import com.example.order_service.entity.CustomerOrder;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * An order as its customer sees it. {@code timeline} is only filled on the single-order read
 * ({@link #withTimeline}); lists and write responses leave it out so they do not load the history.
 */
public record OrderResponse(Long id, String status, BigDecimal totalAmount, String paymentIntentId,
        String paymentClientSecret, List<OrderItemResponse> items,
        Instant createdAt, Instant updatedAt, String paymentMethod, String paymentStatus,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<OrderTimelineEntry> timeline) {
    public static OrderResponse from(CustomerOrder order) {
        return of(order, null);
    }

    /** Includes the status history; the order's history must already be loaded. */
    public static OrderResponse withTimeline(CustomerOrder order) {
        return of(order, order.getHistory().stream().map(OrderTimelineEntry::from).toList());
    }

    private static OrderResponse of(CustomerOrder order, List<OrderTimelineEntry> timeline) {
        return new OrderResponse(order.getId(), order.getStatus().name(), order.getTotalAmount(),
                order.getPaymentIntentId(), order.getPaymentClientSecret(),
                order.getItems().stream().map(OrderItemResponse::from).toList(), order.getCreatedAt(), order.getUpdatedAt(),
                order.getPaymentMethod() == null ? null : order.getPaymentMethod().name(), order.getPaymentStatus(),
                timeline);
    }
}
