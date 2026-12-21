package com.example.auth_service.service;

import com.example.auth_service.entity.EmailToken;
import com.example.auth_service.entity.EmailTokenPurpose;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.exception.ApiException;
import com.example.auth_service.mail.AccountMailer;
import com.example.auth_service.repository.AuthRepo;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Proving that a user controls their email address: the link sent at registration, redeeming it, and re-sending it. */
@Service
public class EmailVerificationService {
    /** At least this long between two verification e-mails to the same user. */
    static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    /** At most this many verification e-mails to the same user in {@link #DAILY_WINDOW}. */
    static final int RESEND_PER_DAY = 5;
    static final Duration DAILY_WINDOW = Duration.ofHours(24);

    /** Result of {@link #verify}: which address is now verified. */
    public record Verified(String email) { }

    /** Result of {@link #resend}: whether a mail was sent, and when the next resend is allowed. */
    public record ResendResult(boolean alreadyVerified, int cooldownSeconds) { }

    private final AuthRepo users;
    private final EmailTokenService tokens;
    private final AccountMailer mailer;
    private final AuditService audit;
    private final Clock clock;

    @Autowired
    public EmailVerificationService(AuthRepo users, EmailTokenService tokens, AccountMailer mailer,
            AuditService audit) {
        this(users, tokens, mailer, audit, Clock.systemUTC());
    }

    EmailVerificationService(AuthRepo users, EmailTokenService tokens, AccountMailer mailer, AuditService audit,
            Clock clock) {
        this.users = users;
        this.tokens = tokens;
        this.mailer = mailer;
        this.audit = audit;
        this.clock = clock;
    }

    /** Called when an account is created: issues the first link. Runs inside the registration transaction. */
    @Transactional
    public void sendInitial(UserAuth user, String requestedIp) {
        if (user.isEmailVerified()) return;
        EmailTokenService.Issued issued = tokens.issue(user, EmailTokenPurpose.VERIFY_EMAIL, null, requestedIp);
        mailer.sendVerification(user, issued.rawToken());
    }

    /**
     * Redeems a verification link. The token is consumed, every other outstanding verification link for the user is
     * retired, and the address is marked verified. An unknown, expired, used or wrong-purpose token is one generic
     * 400.
     */
    @Transactional
    public Verified verify(String rawToken) {
        EmailToken token = tokens.redeem(rawToken, EmailTokenPurpose.VERIFY_EMAIL)
                .orElseThrow(ApiException::invalidLink);
        UserAuth user = users.findById(token.getUserId()).orElseThrow(ApiException::invalidLink);
        boolean first = !user.isEmailVerified();
        user.markEmailVerified();
        users.save(user);
        tokens.invalidateOutstanding(user.getId(), EmailTokenPurpose.VERIFY_EMAIL);
        if (first) audit.record(user.getId(), user.getId(), user.getEmail(), "EMAIL_VERIFIED", null);
        return new Verified(user.getEmail());
    }

    /**
     * Sends a fresh verification link to the signed-in user. At most one every 60 seconds and five a day; beyond that
     * a 429 says when to try again. Already-verified users get a harmless no-op.
     */
    @Transactional
    public ResendResult resend(Long userId, String requestedIp) {
        UserAuth user = users.findById(userId).orElseThrow(() -> ApiException.notFound("Account not found"));
        if (!user.isActive()) throw ApiException.forbidden("This account has been deactivated");
        if (user.isEmailVerified()) return new ResendResult(true, 0);

        Instant now = clock.instant();
        Optional<Instant> last = tokens.lastIssuedAt(userId, EmailTokenPurpose.VERIFY_EMAIL);
        if (last.isPresent()) {
            long wait = Duration.between(now, last.get().plus(RESEND_COOLDOWN)).toSeconds() + 1;
            if (wait > 0) {
                throw ApiException.tooManyRequests(
                        "A verification email was just sent. You can ask for another in " + wait + " seconds.", wait);
            }
        }
        if (tokens.issuedWithin(userId, EmailTokenPurpose.VERIFY_EMAIL, DAILY_WINDOW) >= RESEND_PER_DAY) {
            throw ApiException.tooManyRequests(
                    "You've reached today's limit of verification emails. Please try again tomorrow.",
                    DAILY_WINDOW.toSeconds());
        }
        EmailTokenService.Issued issued = tokens.issue(user, EmailTokenPurpose.VERIFY_EMAIL, null, requestedIp);
        mailer.sendVerification(user, issued.rawToken());
        return new ResendResult(false, (int) RESEND_COOLDOWN.toSeconds());
    }
}
