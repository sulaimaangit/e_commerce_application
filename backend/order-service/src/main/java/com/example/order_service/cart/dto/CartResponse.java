package com.example.order_service.cart.dto;

import java.math.BigDecimal;
import java.util.List;

public record CartResponse(List<CartItemResponse> items, int totalQuantity, BigDecimal totalAmount) { }
