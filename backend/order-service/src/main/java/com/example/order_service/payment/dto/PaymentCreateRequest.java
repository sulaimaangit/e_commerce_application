package com.example.order_service.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record PaymentCreateRequest(@NotNull @Positive Long orderId, @NotBlank @Email String ownerEmail,
        @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount,
        @NotBlank @Pattern(regexp = "INR") String currency,
        @NotBlank @Size(max = 128) String idempotencyKey,
        @Size(max = 20) String paymentMethod) {
    public PaymentCreateRequest(Long orderId, String ownerEmail, BigDecimal amount, String currency,
            String idempotencyKey) {
        this(orderId, ownerEmail, amount, currency, idempotencyKey, null);
    }
}
