package com.example.auth_service.service;

import com.example.auth_service.entity.EmailToken;
import com.example.auth_service.entity.EmailTokenPurpose;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.repository.EmailTokenRepo;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates and redeems the single-use links e-mailed to users. A raw token is 32 random bytes (URL-safe base64) and is
 * returned exactly once, to be put in the e-mail; only its SHA-256 hash is stored.
 */
@Service
public class EmailTokenService {
    private static final SecureRandom RANDOM = new SecureRandom();

    /** A freshly created token: the raw value (for the e-mail only) and the stored row. */
    public record Issued(String rawToken, EmailToken token) { }

    private final EmailTokenRepo tokens;
    private final Clock clock;
    private final Duration verifyTtl;
    private final Duration resetTtl;
    private final Duration changeEmailTtl;

    @Autowired
    public EmailTokenService(EmailTokenRepo tokens,
            @Value("${app.auth.verify-token-ttl:PT24H}") Duration verifyTtl,
            @Value("${app.auth.reset-token-ttl:PT30M}") Duration resetTtl,
            @Value("${app.auth.change-email-token-ttl:PT24H}") Duration changeEmailTtl) {
        this(tokens, Clock.systemUTC(), verifyTtl, resetTtl, changeEmailTtl);
    }

    EmailTokenService(EmailTokenRepo tokens, Clock clock, Duration verifyTtl, Duration resetTtl,
            Duration changeEmailTtl) {
        this.tokens = tokens;
        this.clock = clock;
        this.verifyTtl = verifyTtl;
        this.resetTtl = resetTtl;
        this.changeEmailTtl = changeEmailTtl;
    }

    public Duration ttl(EmailTokenPurpose purpose) {
        return switch (purpose) {
            case VERIFY_EMAIL -> verifyTtl;
            case RESET_PASSWORD -> resetTtl;
            case CHANGE_EMAIL -> changeEmailTtl;
        };
    }

    /** 32 random bytes, URL-safe, no padding (43 characters). */
    public static String newRawToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** SHA-256 of the raw token, hex encoded: the only form that is ever stored or compared. */
    public static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    /**
     * Creates a token for the user. Older unused tokens of the same kind are retired first, so only the newest link
     * works.
     */
    @Transactional
    public Issued issue(UserAuth user, EmailTokenPurpose purpose, String newEmail, String requestedIp) {
        Instant now = clock.instant();
        tokens.invalidateOutstanding(user.getId(), purpose, now);
        String raw = newRawToken();
        EmailToken token = new EmailToken();
        token.setUserId(user.getId());
        token.setPurpose(purpose);
        token.setTokenHash(hash(raw));
        token.setNewEmail(newEmail);
        token.setExpiresAt(now.plus(ttl(purpose)));
        token.setCreatedAt(now);
        token.setRequestedIp(truncate(requestedIp, 45));
        return new Issued(raw, tokens.save(token));
    }

    /**
     * Redeems a token: returns it if it exists, has the right purpose, has not expired and has not been used, and
     * marks it used in the same atomic step. Anything else (unknown, wrong purpose, expired, already used) is empty,
     * and the caller reports one generic "invalid or expired" answer.
     */
    @Transactional
    public Optional<EmailToken> redeem(String rawToken, EmailTokenPurpose purpose) {
        if (rawToken == null || rawToken.isBlank() || rawToken.length() > 128) return Optional.empty();
        String hash = hash(rawToken.trim());
        if (tokens.claim(hash, purpose, clock.instant()) != 1) return Optional.empty();
        return tokens.findByTokenHash(hash);
    }

    /** Retires every still-usable token of one kind for the user (for example other verify links once one worked). */
    @Transactional
    public void invalidateOutstanding(Long userId, EmailTokenPurpose purpose) {
        tokens.invalidateOutstanding(userId, purpose, clock.instant());
    }

    /** Retires every outstanding link of every kind: whoever holds one must not be able to use it any more. */
    @Transactional
    public void invalidateAll(Long userId) {
        for (EmailTokenPurpose purpose : EmailTokenPurpose.values()) invalidateOutstanding(userId, purpose);
    }

    /** How many tokens of this kind were issued to the user within the window (for resend limits). */
    @Transactional(readOnly = true)
    public long issuedWithin(Long userId, EmailTokenPurpose purpose, Duration window) {
        return tokens.countByUserIdAndPurposeAndCreatedAtAfter(userId, purpose, clock.instant().minus(window));
    }

    @Transactional(readOnly = true)
    public Optional<Instant> lastIssuedAt(Long userId, EmailTokenPurpose purpose) {
        return tokens.findFirstByUserIdAndPurposeOrderByCreatedAtDesc(userId, purpose).map(EmailToken::getCreatedAt);
    }

    /** Deletes tokens that expired, or were used, more than {@code olderThan} ago. */
    @Transactional
    public int purge(Duration olderThan) {
        return tokens.deleteStale(clock.instant().minus(olderThan));
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }
}
