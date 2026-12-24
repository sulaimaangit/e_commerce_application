package com.example.order_service.dto;

import com.example.order_service.entity.OrderStatusHistory;
import java.time.Instant;

/**
 * One step of an order's history as its customer sees it. Who made the change (an administrator's email)
 * stays internal; the note is a fixed system phrase such as "Payment received".
 */
public record OrderTimelineEntry(String status, Instant at, String note) {
    public static OrderTimelineEntry from(OrderStatusHistory entry) {
        return new OrderTimelineEntry(entry.getToStatus().name(), entry.getChangedAt(), entry.getNote());
    }
}
