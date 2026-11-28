package com.example.order_service.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ServiceJwtProvider {
    private final SecretKey key;

    public ServiceJwtProvider(@Value("${app.jwt.secret}") String encodedSecret) {
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(encodedSecret));
    }

    public String inventoryToken() {
        Instant now = Instant.now();
        return Jwts.builder().subject("order-service")
                .claim("role", "ROLE_ADMIN")
                .claim("tokenType", "access")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(60)))
                .signWith(key, Jwts.SIG.HS384)
                .compact();
    }
}
