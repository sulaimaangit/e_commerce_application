package com.example.order_service.dto;

import com.example.order_service.entity.CustomerOrder;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(Long id, String status, BigDecimal totalAmount, String paymentIntentId,
        String paymentClientSecret, List<OrderItemResponse> items,
        Instant createdAt, Instant updatedAt, String paymentMethod, String paymentStatus) {
    public static OrderResponse from(CustomerOrder order) {
        return new OrderResponse(order.getId(), order.getStatus().name(), order.getTotalAmount(),
                order.getPaymentIntentId(), order.getPaymentClientSecret(),
                order.getItems().stream().map(OrderItemResponse::from).toList(), order.getCreatedAt(), order.getUpdatedAt(),
                order.getPaymentMethod() == null ? null : order.getPaymentMethod().name(), order.getPaymentStatus());
    }
}
