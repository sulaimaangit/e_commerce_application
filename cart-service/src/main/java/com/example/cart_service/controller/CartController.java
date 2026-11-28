package com.example.cart_service.controller;

import com.example.cart_service.dto.CartItemRequest;
import com.example.cart_service.dto.CartResponse;
import com.example.cart_service.dto.QuantityRequest;
import com.example.cart_service.service.CartService;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {
    private final CartService cartService;

    @GetMapping
    public CartResponse getCart(Principal principal) {
        return cartService.getCart(principal.getName());
    }

    @PostMapping("/items")
    public CartResponse addItem(Principal principal, @Valid @RequestBody CartItemRequest request) {
        return cartService.addItem(principal.getName(), request);
    }

    @PutMapping("/items/{productId}")
    public CartResponse setQuantity(Principal principal, @PathVariable Long productId,
            @Valid @RequestBody QuantityRequest request) {
        return cartService.updateQuantity(principal.getName(), productId, request.quantity());
    }

    @DeleteMapping("/items/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeItem(Principal principal, @PathVariable Long productId) {
        cartService.removeItem(principal.getName(), productId);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(Principal principal) {
        cartService.clear(principal.getName());
    }
}
