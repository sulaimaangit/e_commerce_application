package com.example.order_service.client;

import java.util.List;

public record InventoryReservationRequest(Long orderId, List<InventoryReservationLine> items) { }
