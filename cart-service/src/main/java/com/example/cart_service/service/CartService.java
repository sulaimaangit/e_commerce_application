package com.example.cart_service.service;

import com.example.cart_service.dto.CartItemRequest;
import com.example.cart_service.dto.CartResponse;

public interface CartService {
    CartResponse getCart(String userSubject);
    CartResponse addItem(String userSubject, CartItemRequest request);
    CartResponse updateQuantity(String userSubject, Long productId, int quantity);
    void removeItem(String userSubject, Long productId);
    void clear(String userSubject);
}
