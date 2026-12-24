package com.example.order_service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * {@code paymentMethod} and {@code shippingAddress} are optional so older clients keep working; a missing
 * method means CARD.
 */
public record OrderCreateRequest(@NotEmpty @Size(max = MAX_ITEMS, message = "An order can have at most 50 different products")
        List<@Valid OrderItemRequest> items,
        @Pattern(regexp = "CARD|UPI|CASH_ON_DELIVERY|NET_BANKING", message = "Unsupported payment method")
        String paymentMethod,
        @Valid ShippingAddressRequest shippingAddress) {
    /** Every line costs a catalog lookup and an inventory reservation. */
    public static final int MAX_ITEMS = 50;
    public static final int MAX_QUANTITY = 100;

    public OrderCreateRequest(List<OrderItemRequest> items) {
        this(items, null, null);
    }
}
