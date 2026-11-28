package com.example.cart_service.store;

import java.util.Map;

public interface CartStore {
    Map<Long, Integer> getItems(String userSubject);
    void setQuantity(String userSubject, Long productId, int quantity);
    void removeItem(String userSubject, Long productId);
    void clear(String userSubject);
}
