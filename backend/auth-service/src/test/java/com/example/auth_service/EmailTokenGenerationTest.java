package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.auth_service.service.EmailTokenService;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class EmailTokenGenerationTest {
    @Test
    void tokensAre32RandomBytesInUrlSafeBase64() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 2000; i++) {
            String token = EmailTokenService.newRawToken();
            assertThat(token).matches("[A-Za-z0-9_-]{43}"); // 32 bytes -> 43 characters, no padding, URL-safe
            assertThat(java.util.Base64.getUrlDecoder().decode(token)).hasSize(32);
            seen.add(token);
        }
        assertThat(seen).hasSize(2000); // no repeats
    }

    @Test
    void theHashIsSha256HexAndNotTheToken() {
        String hash = EmailTokenService.hash("abc");
        assertThat(hash).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"); // known SHA-256("abc")
        assertThat(EmailTokenService.hash("abc")).isEqualTo(hash);
        assertThat(EmailTokenService.hash("abd")).isNotEqualTo(hash);
        String token = EmailTokenService.newRawToken();
        assertThat(EmailTokenService.hash(token)).hasSize(64).doesNotContain(token);
    }
}
