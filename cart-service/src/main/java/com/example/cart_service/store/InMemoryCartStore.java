package com.example.cart_service.store;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.cart.store", havingValue = "memory", matchIfMissing = true)
public class InMemoryCartStore implements CartStore {
    private final Map<String, Map<Long, Integer>> carts = new ConcurrentHashMap<>();

    @Override
    public Map<Long, Integer> getItems(String userSubject) {
        return new HashMap<>(carts.getOrDefault(userSubject, Map.of()));
    }

    @Override
    public void setQuantity(String userSubject, Long productId, int quantity) {
        carts.computeIfAbsent(userSubject, ignored -> new ConcurrentHashMap<>()).put(productId, quantity);
    }

    @Override
    public void removeItem(String userSubject, Long productId) {
        Map<Long, Integer> cart = carts.get(userSubject);
        if (cart != null) {
            cart.remove(productId);
            if (cart.isEmpty()) carts.remove(userSubject, cart);
        }
    }

    @Override
    public void clear(String userSubject) {
        carts.remove(userSubject);
    }
}
