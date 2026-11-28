package com.example.cart_service.service;

import com.example.cart_service.dto.CartItemRequest;
import com.example.cart_service.dto.CartItemResponse;
import com.example.cart_service.dto.CartResponse;
import com.example.cart_service.store.CartStore;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class CartServiceImpl implements CartService {
    private final CartStore cartStore;

    @Override
    public CartResponse getCart(String userSubject) {
        return response(cartStore.getItems(userSubject));
    }

    @Override
    public CartResponse addItem(String userSubject, CartItemRequest request) {
        Map<Long, Integer> items = cartStore.getItems(userSubject);
        int quantity = Math.addExact(items.getOrDefault(request.productId(), 0), request.quantity());
        if (quantity > 10000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cart item quantity cannot exceed 10000");
        }
        cartStore.setQuantity(userSubject, request.productId(), quantity);
        return getCart(userSubject);
    }

    @Override
    public CartResponse updateQuantity(String userSubject, Long productId, int quantity) {
        cartStore.setQuantity(userSubject, productId, quantity);
        return getCart(userSubject);
    }

    @Override
    public void removeItem(String userSubject, Long productId) {
        cartStore.removeItem(userSubject, productId);
    }

    @Override
    public void clear(String userSubject) {
        cartStore.clear(userSubject);
    }

    private CartResponse response(Map<Long, Integer> items) {
        List<CartItemResponse> cartItems = items.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.naturalOrder()))
                .map(entry -> new CartItemResponse(entry.getKey(), entry.getValue())).toList();
        int total = items.values().stream().mapToInt(Integer::intValue).sum();
        return new CartResponse(cartItems, total);
    }
}
