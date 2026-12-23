package com.example.order_service.payment.controller;

import com.example.order_service.payment.client.PaymentGateway;
import com.example.order_service.payment.dto.PaymentClientConfig;
import com.example.order_service.payment.dto.PaymentCreateRequest;
import com.example.order_service.payment.dto.PaymentResponse;
import com.example.order_service.payment.service.PaymentService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {
    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);
    private final PaymentService paymentService;
    private final PaymentGateway gateway;
    @Value("${app.idempotency.required:false}")
    private boolean idempotencyRequired;
    @Value("${app.payment.stripe-publishable-key:}")
    private String publishableKey;

    @PostMapping("/internal/intents")
    ResponseEntity<PaymentResponse> create(@Valid @RequestBody PaymentCreateRequest request,
            @RequestHeader(name = "Idempotency-Key", required = false) UUID key) {
        if (key == null) {
            if (idempotencyRequired) {
                throw new org.springframework.web.server.ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Idempotency-Key header is required");
            }
            log.warn("Payment intent request received without an Idempotency-Key");
            return ResponseEntity.status(HttpStatus.CREATED).body(paymentService.createIntent(request));
        }
        var result = paymentService.createIntentIdempotent(request, key);
        return ResponseEntity.status(result.status()).body(result.body());
    }

    @GetMapping("/orders/{orderId}")
    PaymentResponse getForOwner(@PathVariable Long orderId, Principal principal) {
        return paymentService.getForOwner(orderId, principal.getName());
    }

    /** What the storefront needs to collect a payment. The publishable key is public by design. */
    @GetMapping("/config")
    PaymentClientConfig config() {
        String provider = gateway.name();
        return new PaymentClientConfig(provider, "stripe".equals(provider) ? publishableKey : null);
    }

    /** Stub provider only (404 otherwise): lets a developer finish checkout without Stripe. */
    @PostMapping("/orders/{orderId}/simulate-success")
    PaymentResponse simulateSuccess(@PathVariable Long orderId, Principal principal) {
        return paymentService.simulateSuccess(orderId, principal.getName());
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
