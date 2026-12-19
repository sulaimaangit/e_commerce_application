package com.example.order_service.cart.controller;

import com.example.order_service.cart.dto.AddCartItemRequest;
import com.example.order_service.cart.dto.CartResponse;
import com.example.order_service.cart.service.CartService;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {
    private final CartService cartService;

    @PostMapping("/items")
    public CartResponse add(Principal principal, @Valid @RequestBody AddCartItemRequest request) {
        return cartService.add(principal.getName(), request.productId(), request.quantity());
    }

    @GetMapping
    public CartResponse get(Principal principal) {
        return cartService.get(principal.getName());
    }

    @DeleteMapping
    public void clear(Principal principal) {
        cartService.clear(principal.getName());
    }
}
