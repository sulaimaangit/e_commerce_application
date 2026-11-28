package com.example.cart_service.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cart_service.dto.CartItemRequest;
import com.example.cart_service.store.InMemoryCartStore;
import org.junit.jupiter.api.Test;

class CartServiceUnitTest {
    private final CartService cartService = new CartServiceImpl(new InMemoryCartStore());

    @Test
    void storesItemsPerUserAndSupportsQuantityChanges() {
        cartService.addItem("a@example.com", new CartItemRequest(12L, 2));
        cartService.addItem("a@example.com", new CartItemRequest(12L, 3));
        cartService.addItem("b@example.com", new CartItemRequest(12L, 1));

        assertThat(cartService.getCart("a@example.com").totalQuantity()).isEqualTo(5);
        assertThat(cartService.getCart("b@example.com").totalQuantity()).isEqualTo(1);
        assertThat(cartService.updateQuantity("a@example.com", 12L, 4).totalQuantity()).isEqualTo(4);
        cartService.removeItem("a@example.com", 12L);
        assertThat(cartService.getCart("a@example.com").items()).isEmpty();
    }
}
