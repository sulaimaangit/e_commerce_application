package com.example.auth_service.support;

import java.util.List;
import java.util.Optional;

/** The 28 states and 8 union territories. The frontend dropdown is fed from this list, so there is one source. */
public final class IndianStates {
    public static final List<String> ALL = List.of(
            "Andaman and Nicobar Islands", "Andhra Pradesh", "Arunachal Pradesh", "Assam", "Bihar", "Chandigarh",
            "Chhattisgarh", "Dadra and Nagar Haveli and Daman and Diu", "Delhi", "Goa", "Gujarat", "Haryana",
            "Himachal Pradesh", "Jammu and Kashmir", "Jharkhand", "Karnataka", "Kerala", "Ladakh", "Lakshadweep",
            "Madhya Pradesh", "Maharashtra", "Manipur", "Meghalaya", "Mizoram", "Nagaland", "Odisha", "Puducherry",
            "Punjab", "Rajasthan", "Sikkim", "Tamil Nadu", "Telangana", "Tripura", "Uttar Pradesh", "Uttarakhand",
            "West Bengal");

    private IndianStates() { }

    /** The canonical spelling of {@code input} (case-insensitive), or empty if it is not on the list. */
    public static Optional<String> canonical(String input) {
        if (input == null) return Optional.empty();
        String trimmed = input.trim();
        return ALL.stream().filter(state -> state.equalsIgnoreCase(trimmed)).findFirst();
    }
}
