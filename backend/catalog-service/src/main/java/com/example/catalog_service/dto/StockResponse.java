package com.example.catalog_service.dto;

public record StockResponse(Long productId, int availableQuantity, int reservedQuantity, int totalQuantity) { }
