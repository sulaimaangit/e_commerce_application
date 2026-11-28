package com.example.order_service.client;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

@HttpExchange(accept = "application/json", contentType = "application/json")
public interface InventoryClient {
    @PostExchange("/api/inventory/reservations")
    InventoryOperationResponse reserve(@RequestBody InventoryReservationRequest request);

    @PostExchange("/api/inventory/reservations/{orderId}/commit")
    InventoryOperationResponse commit(@PathVariable Long orderId);

    @PostExchange("/api/inventory/reservations/{orderId}/release")
    InventoryOperationResponse release(@PathVariable Long orderId);
}
