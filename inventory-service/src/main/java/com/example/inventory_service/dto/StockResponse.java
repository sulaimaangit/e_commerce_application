package com.example.inventory_service.dto;

import com.example.inventory_service.entity.InventoryStock;
import java.time.Instant;

public record StockResponse(Long productId, int onHand, int reserved, int available, Instant updatedAt) {
    public static StockResponse from(InventoryStock stock) {
        return new StockResponse(stock.getProductId(), stock.getOnHand(), stock.getReserved(),
                stock.getOnHand() - stock.getReserved(), stock.getUpdatedAt());
    }
}
