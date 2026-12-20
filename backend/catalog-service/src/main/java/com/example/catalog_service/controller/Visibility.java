package com.example.catalog_service.controller;

import com.example.catalog_service.exception.ApiException;
import org.springframework.security.core.Authentication;

final class Visibility {
    private Visibility() { }

    /** Inactive records are admin-only: asking for them without the admin role is rejected, not silently ignored. */
    static boolean includeInactive(boolean requested, Authentication authentication) {
        if (!requested) return false;
        boolean admin = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        if (!admin) {
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Only administrators can list inactive records", java.util.List.of());
        }
        return true;
    }
}
