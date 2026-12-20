package com.example.auth_service.support;

import java.util.Optional;

/** Indian mobile numbers, stored as +91 followed by ten digits starting 6-9. */
public final class PhoneNumbers {
    private PhoneNumbers() { }

    /**
     * Accepts "98765 43210", "+91 98765-43210", "919876543210" and "09876543210" and returns "+919876543210";
     * anything else (landlines, other countries, wrong length) is empty.
     */
    public static Optional<String> normalise(String input) {
        if (input == null) return Optional.empty();
        String digits = input.trim().replaceAll("[\\s\\-().]", "");
        if (digits.startsWith("+")) {
            if (!digits.startsWith("+91")) return Optional.empty();
            digits = digits.substring(3);
        } else if (digits.length() == 12 && digits.startsWith("91")) {
            digits = digits.substring(2);
        } else if (digits.length() == 11 && digits.startsWith("0")) {
            digits = digits.substring(1);
        }
        return digits.matches("[6-9][0-9]{9}") ? Optional.of("+91" + digits) : Optional.empty();
    }
}
