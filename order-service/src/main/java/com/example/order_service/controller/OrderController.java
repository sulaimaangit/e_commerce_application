package com.example.order_service.controller;

import com.example.order_service.dto.OrderCreateRequest;
import com.example.order_service.dto.OrderPageResponse;
import com.example.order_service.dto.OrderResponse;
import com.example.order_service.service.OrderService;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {
    private final OrderService orderService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse create(Principal principal, @Valid @RequestBody OrderCreateRequest request) {
        return OrderResponse.from(orderService.create(principal.getName(), request));
    }

    @GetMapping
    public OrderPageResponse listMine(Principal principal,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return OrderPageResponse.from(orderService.listMine(principal.getName(), pageRequest(page, size))
                .map(OrderResponse::from));
    }

    @GetMapping("/{id}")
    public OrderResponse getMine(Principal principal, @PathVariable Long id) {
        return OrderResponse.from(orderService.getMine(principal.getName(), id));
    }

    @PutMapping("/{id}")
    public OrderResponse edit(Principal principal, @PathVariable Long id,
            @Valid @RequestBody OrderCreateRequest request) {
        return OrderResponse.from(orderService.edit(principal.getName(), id, request));
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(Principal principal, @PathVariable Long id) {
        return OrderResponse.from(orderService.cancel(principal.getName(), id));
    }

    private PageRequest pageRequest(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Page must be non-negative and size must be between 1 and 100");
        }
        return PageRequest.of(page, size);
    }
}
