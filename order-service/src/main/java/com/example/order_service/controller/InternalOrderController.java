package com.example.order_service.controller;

import com.example.order_service.dto.PaymentResultRequest;
import com.example.order_service.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/orders")
@RequiredArgsConstructor
public class InternalOrderController {
    private final OrderService orderService;
    @PostMapping("/{id}/payment-result")
    public void paymentResult(@PathVariable Long id, @Valid @RequestBody PaymentResultRequest request) {
        orderService.applyPaymentResult(id, request.succeeded(), request.paymentId());
    }
}
