package com.example.auth_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddressRequest(
        @NotBlank(message = "Give the address a label") @Size(max = 30, message = "Label is too long") String label,
        @NotBlank(message = "Recipient name is required") @Size(max = 100, message = "Name must be 2 to 100 characters") String recipientName,
        @NotBlank(message = "Phone number is required") String phone,
        @NotBlank(message = "Address is required") @Size(max = 200, message = "Address is too long") String line1,
        @Size(max = 200, message = "Address line 2 is too long") String line2,
        @Size(max = 100, message = "Landmark is too long") String landmark,
        @NotBlank(message = "City is required") @Size(max = 100, message = "City is too long") String city,
        @NotBlank(message = "State is required") String state,
        @NotBlank(message = "PIN code is required") String pincode,
        Boolean isDefault) { }
