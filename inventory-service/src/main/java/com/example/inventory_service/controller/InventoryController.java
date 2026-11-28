package com.example.inventory_service.controller;

import com.example.inventory_service.dto.ReservationRequest;
import com.example.inventory_service.dto.ReservationResponse;
import com.example.inventory_service.dto.StockRequest;
import com.example.inventory_service.dto.StockResponse;
import com.example.inventory_service.service.InventoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {
    private final InventoryService inventoryService;

    @GetMapping("/stock/{productId}")
    public StockResponse getStock(@PathVariable Long productId) {
        return inventoryService.getStock(productId);
    }

    @PutMapping("/stock/{productId}")
    public StockResponse setStock(@PathVariable Long productId, @Valid @RequestBody StockRequest request) {
        return inventoryService.setStock(productId, request.onHand());
    }

    @PostMapping("/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    public ReservationResponse reserve(@Valid @RequestBody ReservationRequest request) {
        return inventoryService.reserve(request);
    }

    @GetMapping("/reservations/{orderId}")
    public ReservationResponse getReservation(@PathVariable Long orderId) {
        return inventoryService.getReservation(orderId);
    }

    @PostMapping("/reservations/{orderId}/commit")
    public ReservationResponse commit(@PathVariable Long orderId) {
        return inventoryService.commit(orderId);
    }

    @PostMapping("/reservations/{orderId}/release")
    public ReservationResponse release(@PathVariable Long orderId) {
        return inventoryService.release(orderId);
    }
}
