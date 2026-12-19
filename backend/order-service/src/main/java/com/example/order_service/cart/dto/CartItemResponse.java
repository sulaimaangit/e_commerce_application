package com.example.order_service.cart.dto;

import com.example.order_service.client.ProductDetails;
import java.math.BigDecimal;

public record CartItemResponse(Long productId, String productName, int quantity, BigDecimal unitPrice,
                               BigDecimal lineTotal) {
    public static CartItemResponse from(Long productId, int quantity, ProductDetails product) {
        return new CartItemResponse(productId, product.name(), quantity, product.price(),
                product.price().multiply(BigDecimal.valueOf(quantity)));
    }
}
