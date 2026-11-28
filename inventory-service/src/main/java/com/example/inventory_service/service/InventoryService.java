package com.example.inventory_service.service;

import com.example.inventory_service.dto.ReservationRequest;
import com.example.inventory_service.dto.ReservationResponse;
import com.example.inventory_service.dto.StockResponse;

public interface InventoryService {
    StockResponse getStock(Long productId);
    StockResponse setStock(Long productId, int onHand);
    StockResponse initializeStock(Long productId, int onHand);
    ReservationResponse reserve(ReservationRequest request);
    ReservationResponse commit(Long orderId);
    ReservationResponse release(Long orderId);
    ReservationResponse getReservation(Long orderId);
}
