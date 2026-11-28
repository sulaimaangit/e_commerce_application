package com.example.inventory_service.dto;

import com.example.inventory_service.entity.InventoryReservation;
import java.time.Instant;
import java.util.List;

public record ReservationResponse(Long orderId, String status, List<ReservationItemResponse> items,
        Instant createdAt, Instant updatedAt) {
    public static ReservationResponse from(InventoryReservation reservation) {
        return new ReservationResponse(reservation.getOrderId(), reservation.getStatus().name(),
                reservation.getItems().stream().map(item -> new ReservationItemResponse(
                        item.getProductId(), item.getQuantity())).toList(),
                reservation.getCreatedAt(), reservation.getUpdatedAt());
    }
}
