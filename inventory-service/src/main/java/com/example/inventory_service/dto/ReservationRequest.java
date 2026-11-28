package com.example.inventory_service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record ReservationRequest(@NotNull @Positive Long orderId,
        @NotEmpty List<@Valid ReservationItemRequest> items) { }
