package com.example.auth_service.controller;

import jakarta.servlet.http.HttpServletRequest;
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

    /**
     * The caller's address as the gateway worked it out (it always overwrites this header), else the socket address.
     * X-Forwarded-For is not read here: part of it is whatever the client chose to send.
     */
    static String clientIp(HttpServletRequest request) {
        String resolved = request.getHeader("X-Client-Ip");
        return resolved == null || resolved.isBlank() ? request.getRemoteAddr() : resolved.trim();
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
