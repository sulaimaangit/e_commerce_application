package com.example.auth_service.support;

import com.example.auth_service.security.GoogleIdTokenVerifier;
import io.jsonwebtoken.Jwts;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Signs Google-style ID tokens with a throwaway RSA key and builds a verifier that trusts only that key. */
public final class GoogleTestTokens {
    public static final String CLIENT_ID = "test-client-id.apps.googleusercontent.com";
    private static final KeyPair KEYS = generate();

    private GoogleTestTokens() { }

    private static KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    public static GoogleIdTokenVerifier verifier() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) KEYS.getPublic()).build();
        return new GoogleIdTokenVerifier(GoogleIdTokenVerifier.withValidators(decoder, CLIENT_ID), CLIENT_ID);
    }

    public static Builder token() {
        return new Builder();
    }

    public static final class Builder {
        private String subject = "google-sub-1";
        private String email = "someone@gmail.com";
        private Object emailVerified = true;
        private String name = "Some One";
        private String picture = "https://lh3.googleusercontent.com/a/photo";
        private String audience = CLIENT_ID;
        private String issuer = "https://accounts.google.com";
        private Instant expires = Instant.now().plusSeconds(3600);
        private boolean signWithOtherKey;

        public Builder subject(String value) { this.subject = value; return this; }
        public Builder email(String value) { this.email = value; return this; }
        public Builder emailVerified(Object value) { this.emailVerified = value; return this; }
        public Builder name(String value) { this.name = value; return this; }
        public Builder picture(String value) { this.picture = value; return this; }
        public Builder audience(String value) { this.audience = value; return this; }
        public Builder issuer(String value) { this.issuer = value; return this; }
        public Builder expires(Instant value) { this.expires = value; return this; }
        public Builder signedByStranger() { this.signWithOtherKey = true; return this; }

        public String build() {
            var builder = Jwts.builder().issuer(issuer).subject(subject).audience().add(audience).and()
                    .claim("email", email).claim("email_verified", emailVerified)
                    .issuedAt(Date.from(Instant.now().minusSeconds(10))).expiration(Date.from(expires));
            if (name != null) builder.claim("name", name);
            if (picture != null) builder.claim("picture", picture);
            return builder.signWith((signWithOtherKey ? generate() : KEYS).getPrivate()).compact();
        }
    }
}
