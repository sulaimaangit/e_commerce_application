package com.example.auth_service.dto;

import com.example.auth_service.entity.UserAddress;
import java.time.Instant;

public record AddressResponse(Long id, String label, String recipientName, String phone, String line1, String line2,
        String landmark, String city, String state, String pincode, boolean isDefault, Instant createdAt,
        Instant updatedAt) {
    public static AddressResponse from(UserAddress a) {
        return new AddressResponse(a.getId(), a.getLabel(), a.getRecipientName(), a.getPhone(), a.getLine1(),
                a.getLine2(), a.getLandmark(), a.getCity(), a.getState(), a.getPincode(), a.isDefaultAddress(),
                a.getCreatedAt(), a.getUpdatedAt());
    }
}
