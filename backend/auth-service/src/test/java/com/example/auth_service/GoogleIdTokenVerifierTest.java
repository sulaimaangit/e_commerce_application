package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.auth_service.security.GoogleIdTokenVerifier;
import com.example.auth_service.support.GoogleTestTokens;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.server.ResponseStatusException;

class GoogleIdTokenVerifierTest {
    private final GoogleIdTokenVerifier verifier = GoogleTestTokens.verifier();

    @Test
    void acceptsAValidTokenAndNormalisesTheEmail() {
        var identity = verifier.verify(GoogleTestTokens.token().email("  Some.One@Gmail.com ").build());
        assertThat(identity.subject()).isEqualTo("google-sub-1");
        assertThat(identity.email()).isEqualTo("some.one@gmail.com");
        assertThat(identity.name()).isEqualTo("Some One");
        assertThat(identity.pictureUrl()).startsWith("https://");
    }

    @Test
    void acceptsTheBareIssuerGoogleAlsoUses() {
        assertThat(verifier.verify(GoogleTestTokens.token().issuer("accounts.google.com").build()).email())
                .isEqualTo("someone@gmail.com");
    }

    @Test
    void rejectsATokenIssuedForAnotherApplication() {
        assertThatThrownBy(() -> verifier.verify(GoogleTestTokens.token().audience("someone-elses-client").build()))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void rejectsAnExpiredToken() {
        assertThatThrownBy(() -> verifier.verify(GoogleTestTokens.token().expires(Instant.now().minusSeconds(600)).build()))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void rejectsAWrongIssuer() {
        assertThatThrownBy(() -> verifier.verify(GoogleTestTokens.token().issuer("https://evil.example").build()))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void rejectsAnUnverifiedEmailInEveryShapeItCanTake() {
        for (Object unverified : new Object[] {false, "false", "no", "", "yes please"}) {
            assertThatThrownBy(() -> verifier.verify(GoogleTestTokens.token().emailVerified(unverified).build()))
                    .as("email_verified=" + unverified).isInstanceOf(BadCredentialsException.class);
        }
        assertThat(verifier.verify(GoogleTestTokens.token().emailVerified("true").build()).email()).isNotBlank();
    }

    @Test
    void rejectsATokenSignedWithSomeoneElsesKeyOrNotSignedAtAll() {
        assertThatThrownBy(() -> verifier.verify(GoogleTestTokens.token().signedByStranger().build()))
                .isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> verifier.verify("not.a.jwt")).isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> verifier.verify("eyJhbGciOiJub25lIn0.eyJzdWIiOiIxIn0.")).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void rejectsATokenWithoutAnEmailOrSubject() {
        assertThatThrownBy(() -> verifier.verify(GoogleTestTokens.token().email("").build()))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void reportsAnUnconfiguredClientIdAsUnavailableNotAsABadToken() {
        GoogleIdTokenVerifier unconfigured = GoogleIdTokenVerifier.forClient("");
        assertThat(unconfigured.configured()).isFalse();
        assertThatThrownBy(() -> unconfigured.verify("anything")).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE.value()));
    }

    @Test
    void reportsAnUnreachableKeySetAsUnavailableNotAsABadToken() {
        var broken = new GoogleIdTokenVerifier(token -> { throw new JwtException("Couldn't retrieve remote JWK set"); },
                GoogleTestTokens.CLIENT_ID);
        assertThatThrownBy(() -> broken.verify("a.b.c")).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode().value()).isEqualTo(503));
    }
}
