package com.example.payment_service.controller;

import com.example.payment_service.dto.PaymentCreateRequest;
import com.example.payment_service.dto.PaymentResponse;
import com.example.payment_service.service.PaymentService;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {
    private final PaymentService paymentService;

    @PostMapping("/internal/intents")
    @ResponseStatus(HttpStatus.CREATED)
    PaymentResponse create(@Valid @RequestBody PaymentCreateRequest request) {
        return paymentService.createIntent(request);
    }

    @GetMapping("/orders/{orderId}")
    PaymentResponse getForOwner(@PathVariable Long orderId, Principal principal) {
        return paymentService.getForOwner(orderId, principal.getName());
    }

    @PostMapping("/internal/orders/{orderId}/refund")
    PaymentResponse refund(@PathVariable Long orderId) { return paymentService.refund(orderId); }

    @PostMapping("/internal/{paymentId}/cancel")
    org.springframework.http.ResponseEntity<Void> cancel(@PathVariable Long paymentId) {
        paymentService.cancel(paymentId);
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    @PostMapping("/webhooks/stripe")
    org.springframework.http.ResponseEntity<Void> webhook(@RequestBody String payload,
            @RequestHeader(name = "Stripe-Signature", required = false) String signature) {
        paymentService.handleWebhook(payload, signature);
        return org.springframework.http.ResponseEntity.ok().build();
    }
}
