package com.example.catalog_service.service;

import com.example.catalog_service.entity.Inventory;
import com.example.catalog_service.entity.InventoryMovement;
import com.example.catalog_service.entity.MovementType;
import com.example.catalog_service.repository.InventoryMovementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Writes stock history. Call it after the inventory row has been changed so the "after" balances are right. */
@Component
@RequiredArgsConstructor
public class InventoryLedger {
    public static final String SYSTEM = "system";
    private final InventoryMovementRepository movements;

    public InventoryMovement record(Inventory inventory, MovementType type, int onHandDelta, int reservedDelta,
            String reason, String note, String actor, Long orderId) {
        InventoryMovement movement = new InventoryMovement();
        movement.setProductId(inventory.getProductId());
        movement.setType(type);
        movement.setOnHandDelta(onHandDelta);
        movement.setReservedDelta(reservedDelta);
        movement.setOnHandAfter(inventory.getAvailableQuantity() + inventory.getReservedQuantity());
        movement.setReservedAfter(inventory.getReservedQuantity());
        movement.setReason(reason);
        movement.setNote(note);
        movement.setActor(actor == null || actor.isBlank() ? SYSTEM : actor);
        movement.setOrderId(orderId);
        return movements.save(movement);
    }

    /** The signed-in admin's email, or "system" outside a web request (saga consumers). */
    public static String currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) {
            return SYSTEM;
        }
        return authentication.getName();
    }
}
