package com.example.order_service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import java.util.List;

/**
 * {@code paymentMethod} and {@code shippingAddress} are optional so older clients keep working; a missing
 * method means CARD.
 */
public record OrderCreateRequest(@NotEmpty List<@Valid OrderItemRequest> items,
        @Pattern(regexp = "CARD|UPI|CASH_ON_DELIVERY|NET_BANKING", message = "Unsupported payment method")
        String paymentMethod,
        @Valid ShippingAddressRequest shippingAddress) {
    public OrderCreateRequest(List<OrderItemRequest> items) {
        this(items, null, null);
    }
}
