package com.example.common.security;

import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/**
 * The HMAC-SHA384 key that signs access tokens and that every service verifies them with. Whoever knows it can mint
 * an administrator token, so a key that is missing, too short, or printed anywhere in this repository is refused and
 * the service does not start. There is no profile or switch that turns this off.
 */
public final class JwtSigningKey {
    /** HS384 needs a key at least as long as its output. */
    public static final int MIN_BYTES = 48;

    private static final String HOW_TO = " Generate one with: openssl rand -base64 48";

    /** Values that were committed as development defaults or examples: anyone can read them, so none is a secret. */
    private static final List<byte[]> PUBLISHED = List.of(
            decodeKnown("VGhpcy1pcy1hLWZha2UtZXhhbXBsZS1rZXktZG8tbm90LXVzZS1pbi1wcm9kdWN0aW9uISE="),
            decodeKnown("VGhpcy1pcy1hLWRldi1vbmx5LXVzZXItc2VydmljZS1qd3Qtc2VjcmV0LWtleS0zMi1ieXRlcyE="));

    private JwtSigningKey() { }

    /** The key for a Base64 {@code JWT_SECRET}; throws (without repeating the value) if it must not be used. */
    public static SecretKey from(String base64Secret) {
        if (base64Secret == null || base64Secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET is not set." + HOW_TO);
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(base64Secret.trim());
        } catch (IllegalArgumentException exception) {
            // the cause is dropped on purpose: its message quotes a character of the secret
            throw new IllegalStateException("JWT_SECRET is not valid Base64." + HOW_TO);
        }
        if (key.length < MIN_BYTES) {
            throw new IllegalStateException("JWT_SECRET is too short: it must decode to at least " + MIN_BYTES
                    + " bytes." + HOW_TO);
        }
        for (byte[] published : PUBLISHED) {
            if (MessageDigest.isEqual(published, key)) {
                throw new IllegalStateException("JWT_SECRET is an example value published in the repository, so anyone "
                        + "could forge an administrator token with it." + HOW_TO);
            }
        }
        return new SecretKeySpec(key, "HmacSHA384");
    }

    private static byte[] decodeKnown(String value) {
        return Base64.getDecoder().decode(value);
    }
}
