package com.example.auth_service.security;

import com.example.auth_service.entity.UserAuth;
import com.example.common.security.JwtSigningKey;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long accessExpirationMillis;
    private final long refreshExpirationMillis;
    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-ms}") long accessExpirationMillis,
            @Value("${app.jwt.refresh-expiration-ms}") long refreshExpirationMillis
    ) {
        this.signingKey = JwtSigningKey.from(secret);
        this.accessExpirationMillis = accessExpirationMillis;
        this.refreshExpirationMillis = refreshExpirationMillis;
    }

    public String generateAccessToken(UserAuth user) {
        return generateToken(user, "access", accessExpirationMillis);
    }

    /**
     * An access token that also names the refresh-token family (session) it belongs to, in the {@code sid} claim.
     * Account endpoints use it to keep the caller's own session when revoking all the others; the refresh cookie
     * itself is only sent to /api/auth, so they cannot see it.
     */
    public String generateAccessToken(UserAuth user, UUID sessionFamilyId) {
        return generateToken(user, "access", accessExpirationMillis, null, sessionFamilyId);
    }

    public String generateRefreshToken(UserAuth user, UUID familyId) {
        return generateToken(user, "refresh", refreshExpirationMillis, familyId);
    }

    private String generateToken(UserAuth user, String tokenType, long expirationMillis) {
        return generateToken(user, tokenType, expirationMillis, null);
    }

    private String generateToken(UserAuth user, String tokenType, long expirationMillis, UUID familyId) {
        return generateToken(user, tokenType, expirationMillis, familyId, null);
    }

    private String generateToken(UserAuth user, String tokenType, long expirationMillis, UUID familyId,
            UUID sessionId) {
        Instant now = Instant.now();
        var token = Jwts.builder()
                .subject(user.getEmail())
                .claim("userId", user.getId())
                .claim("name", user.getName())
                .claim("role", user.getRole())
                // order-service refuses to create orders while this is false; it is re-read from the database on
                // every refresh, so verifying an address takes effect at the next token refresh
                .claim("emailVerified", user.isEmailVerified())
                .claim("tokenType", tokenType)
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(expirationMillis)));
        if (familyId != null) {
            token.claim("familyId", familyId.toString());
        }
        if (sessionId != null) {
            token.claim("sid", sessionId.toString());
        }
        // named explicitly: otherwise a longer key would silently switch to HS512, which no service accepts
        return token.signWith(signingKey, Jwts.SIG.HS384).compact();
    }

    public RefreshTokenClaims extractRefreshClaims(String token) {
        if (token == null || token.isBlank()) {
            throw new BadCredentialsException("A refresh token is required");
        }

        Claims claims;
        boolean expired = false;
        try {
            claims = extractAllClaims(token);
        } catch (ExpiredJwtException exception) {
            claims = exception.getClaims();
            expired = true;
        }
        if (!"refresh".equals(claims.get("tokenType", String.class))) {
            throw new BadCredentialsException("A refresh token is required");
        }
        try {
            Date expiration = claims.getExpiration();
            String familyId = claims.get("familyId", String.class);
            if (expiration == null || claims.getSubject() == null) {
                throw new IllegalArgumentException();
            }
            Instant expiresAt = expiration.toInstant();
            return new RefreshTokenClaims(claims.getSubject(),
                    familyId == null ? null : UUID.fromString(familyId), expiresAt,
                    expired || !expiresAt.isAfter(Instant.now()));
        } catch (IllegalArgumentException exception) {
            throw new BadCredentialsException("Invalid refresh token", exception);
        }
    }

    public Claims extractAccessClaims(String token) {
        Claims claims = extractAllClaims(token);
        if (!"access".equals(claims.get("tokenType", String.class))) {
            throw new JwtException("An access token is required");
        }
        return claims;
    }

    public boolean isTokenValid(String token, String username) {
        return extractAccessClaims(token).getSubject().equals(username);
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token).getPayload();
    }

    public record RefreshTokenClaims(String subject, UUID familyId, Instant expiresAt, boolean expired) { }
}
