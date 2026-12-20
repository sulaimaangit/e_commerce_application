package com.example.catalog_service.dto;

import com.example.catalog_service.entity.InventoryMovement;
import java.time.Instant;

public record MovementResponse(Long id, String type, int onHandDelta, int reservedDelta, int onHandAfter,
        int reservedAfter, String reason, String note, String actor, Long orderId, Instant at) {
    public static MovementResponse from(InventoryMovement m) {
        return new MovementResponse(m.getId(), m.getType().name(), m.getOnHandDelta(), m.getReservedDelta(),
                m.getOnHandAfter(), m.getReservedAfter(), m.getReason(), m.getNote(), m.getActor(), m.getOrderId(),
                m.getCreatedAt());
    }
}
