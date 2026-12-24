package com.example.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class JwtSigningKeyTest {

    private static String random(int bytes) {
        byte[] key = new byte[bytes];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }

    @Test
    void aRandomKeyOfAtLeast48BytesIsAccepted() {
        assertThat(JwtSigningKey.from(random(48)).getAlgorithm()).isEqualTo("HmacSHA384");
        assertThat(JwtSigningKey.from(random(64) + "\n").getEncoded()).hasSize(64);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void aMissingKeyIsRefused(String secret) {
        assertThatThrownBy(() -> JwtSigningKey.from(secret)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not set");
    }

    @Test
    void aShortKeyIsRefused() {
        assertThatThrownBy(() -> JwtSigningKey.from(random(47))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("too short");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "VGhpcy1pcy1hLWZha2UtZXhhbXBsZS1rZXktZG8tbm90LXVzZS1pbi1wcm9kdWN0aW9uISE=",
            "VGhpcy1pcy1hLWRldi1vbmx5LXVzZXItc2VydmljZS1qd3Qtc2VjcmV0LWtleS0zMi1ieXRlcyE="})
    void keysPublishedInTheRepositoryAreRefusedInEveryProfile(String published) {
        assertThatThrownBy(() -> JwtSigningKey.from(published)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("published").hasMessageNotContaining(published);
    }

    @Test
    void anInvalidValueIsRefusedWithoutEchoingIt() {
        assertThatThrownBy(() -> JwtSigningKey.from("generate-me-with_openssl!")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Base64").hasMessageNotContaining("generate-me").hasNoCause();
    }
}
