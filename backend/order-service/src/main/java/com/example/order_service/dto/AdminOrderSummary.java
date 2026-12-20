package com.example.order_service.dto;

import com.example.order_service.entity.CustomerOrder;
import java.math.BigDecimal;
import java.time.Instant;

public record AdminOrderSummary(Long id, String orderNumber, Instant createdAt, String customerName,
        String customerEmail, int itemCount, BigDecimal totalAmount, String status, String paymentMethod,
        String paymentStatus) {
    public static AdminOrderSummary from(CustomerOrder order, int itemCount) {
        return new AdminOrderSummary(order.getId(), orderNumber(order.getId()), order.getCreatedAt(),
                order.getCustomerName(), order.getOwnerEmail(), itemCount, order.getTotalAmount(),
                order.getStatus().name(), order.getPaymentMethod().name(), order.getPaymentStatus());
    }

    public static String orderNumber(Long id) {
        return "RF-%06d".formatted(id);
    }
}
