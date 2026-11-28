package com.example.auth_service.security;

import com.example.auth_service.entity.UserAuth;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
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
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        this.accessExpirationMillis = accessExpirationMillis;
        this.refreshExpirationMillis = refreshExpirationMillis;
    }

    public String generateAccessToken(UserAuth user) {
        return generateToken(user, "access", accessExpirationMillis);
    }

    public String generateRefreshToken(UserAuth user) {
        return generateToken(user, "refresh", refreshExpirationMillis);
    }

    private String generateToken(UserAuth user, String tokenType, long expirationMillis) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(user.getEmail())
                .claim("userId", user.getId())
                .claim("name", user.getName())
                .claim("role", user.getRole())
                .claim("tokenType", tokenType)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(expirationMillis)))
                .signWith(signingKey)
                .compact();
    }

    public String extractRefreshUsername(String token) {
        Claims claims = extractAllClaims(token);
        if (!"refresh".equals(claims.get("tokenType", String.class))) {
            throw new BadCredentialsException("A refresh token is required");
        }
        return claims.getSubject();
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
}
