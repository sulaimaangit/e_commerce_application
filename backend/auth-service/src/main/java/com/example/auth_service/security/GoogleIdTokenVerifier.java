package com.example.auth_service.security;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.web.server.ResponseStatusException;

/**
 * Verifies a Google ID token on the server: signature against Google's published keys, audience equal to our
 * client id, Google as issuer, not expired, and a verified email. Nothing from the token is trusted before that.
 */
public class GoogleIdTokenVerifier {
    public static final String JWKS_URI = "https://www.googleapis.com/oauth2/v3/certs";
    private static final List<String> ISSUERS = List.of("https://accounts.google.com", "accounts.google.com");

    private final JwtDecoder decoder;
    private final String clientId;

    /** The decoder is injected so tests can use their own keys instead of calling Google. */
    public GoogleIdTokenVerifier(JwtDecoder decoder, String clientId) {
        this.decoder = decoder;
        this.clientId = clientId == null ? "" : clientId.trim();
    }

    public static GoogleIdTokenVerifier forClient(String clientId) {
        return new GoogleIdTokenVerifier(decoder(clientId), clientId);
    }

    /** The same checks as {@link #forClient}, over any decoder (e.g. one using a test key). */
    public static JwtDecoder withValidators(NimbusJwtDecoder decoder, String clientId) {
        // Google uses either form of its issuer; the bare one is not a URL, so read the raw claim.
        OAuth2TokenValidator<Jwt> issuer = jwt -> ISSUERS.contains(String.valueOf(jwt.getClaims().get("iss")))
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Wrong issuer", null));
        OAuth2TokenValidator<Jwt> audience = jwt -> jwt.getAudience() != null && jwt.getAudience().contains(clientId)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Wrong audience", null));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(), issuer, audience));
        return decoder;
    }

    private static JwtDecoder decoder(String clientId) {
        return withValidators(NimbusJwtDecoder.withJwkSetUri(JWKS_URI).build(), clientId);
    }

    public boolean configured() {
        return !clientId.isEmpty();
    }

    public GoogleIdentity verify(String idToken) {
        if (!configured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not configured");
        }
        Jwt jwt;
        try {
            jwt = decoder.decode(idToken);
        } catch (BadJwtException exception) {
            throw new BadCredentialsException("The Google sign-in could not be verified", exception);
        } catch (JwtException exception) {
            // Typically Google's keys could not be fetched: not the caller's fault, and worth retrying.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Google sign-in is temporarily unavailable. Please try again.");
        }
        Object verified = jwt.getClaims().get("email_verified");
        boolean emailVerified = Boolean.TRUE.equals(verified) || "true".equalsIgnoreCase(String.valueOf(verified));
        String email = jwt.getClaimAsString("email");
        String subject = jwt.getSubject();
        if (!emailVerified || email == null || email.isBlank() || subject == null || subject.isBlank()) {
            throw new BadCredentialsException("The Google account's email address is not verified");
        }
        return new GoogleIdentity(subject, email.trim().toLowerCase(Locale.ROOT), jwt.getClaimAsString("name"),
                jwt.getClaimAsString("picture"), jwt.getExpiresAt());
    }

    public record GoogleIdentity(String subject, String email, String name, String pictureUrl, Instant expiresAt) { }
}
