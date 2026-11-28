package com.example.order_service.dto;

import jakarta.validation.constraints.NotNull;

public record PaymentResultRequest(@NotNull Boolean succeeded, @NotNull Long paymentId) { }
