package com.example.auth_service.controller;

import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

/** Who is calling, taken from the verified access token. */
final class Callers {
    private Callers() { }

    static Long userId(Jwt jwt) {
        Object id = jwt.getClaim("userId");
        if (!(id instanceof Number number)) throw new org.springframework.security.authentication.BadCredentialsException("Invalid token");
        return number.longValue();
    }

    /** The refresh-token family this access token belongs to, if it carries one (older tokens do not). */
    static UUID sessionId(Jwt jwt) {
        String sid = jwt.getClaimAsString("sid");
        try {
            return sid == null ? null : UUID.fromString(sid);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
