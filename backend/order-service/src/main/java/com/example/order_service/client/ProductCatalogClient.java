package com.example.order_service.client;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange(accept = "application/json")
public interface ProductCatalogClient {
    @GetExchange("/api/products/{productId}")
    ProductDetails findById(@PathVariable Long productId);
}
