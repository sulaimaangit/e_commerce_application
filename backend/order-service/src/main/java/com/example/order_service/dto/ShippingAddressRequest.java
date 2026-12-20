package com.example.order_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Delivery details captured at checkout and stored on the order as a snapshot. */
public record ShippingAddressRequest(
        @NotBlank @Size(max = 150) String recipientName,
        @NotBlank @Size(max = 30) String phone,
        @NotBlank @Size(max = 200) String line1,
        @Size(max = 200) String line2,
        @NotBlank @Size(max = 100) String city,
        @NotBlank @Size(max = 100) String state,
        @NotBlank @Size(max = 12) String postalCode,
        @Pattern(regexp = "[A-Za-z]{2}") String country) { }
