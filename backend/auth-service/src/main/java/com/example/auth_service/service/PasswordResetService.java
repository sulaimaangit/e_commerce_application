package com.example.auth_service.service;

import com.example.auth_service.entity.EmailToken;
import com.example.auth_service.entity.EmailTokenPurpose;
import com.example.auth_service.entity.RefreshTokenStatus;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.exception.ApiException;
import com.example.auth_service.mail.AccountMailer;
import com.example.auth_service.repository.AuthRepo;
import com.example.auth_service.repository.RefreshTokenSessionRepo;
import com.example.auth_service.support.EmailPolicy;
import com.example.auth_service.support.PasswordPolicy;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "Forgot password": asking for a link, and using it to choose a new password. */
@Service
public class PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    /** Per account: at most this many reset e-mails an hour (extra requests are silently ignored). */
    static final int PER_HOUR = 3;

    private final AuthRepo users;
    private final RefreshTokenSessionRepo sessions;
    private final EmailTokenService tokens;
    private final AccountMailer mailer;
    private final EmailPolicy emailPolicy;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    public PasswordResetService(AuthRepo users, RefreshTokenSessionRepo sessions, EmailTokenService tokens,
            AccountMailer mailer, EmailPolicy emailPolicy, PasswordEncoder encoder, AuditService audit) {
        this.users = users;
        this.sessions = sessions;
        this.tokens = tokens;
        this.mailer = mailer;
        this.emailPolicy = emailPolicy;
        this.encoder = encoder;
        this.audit = audit;
    }

    /**
     * Sends a reset link if the address belongs to an active account. The caller always gets the same answer whether
     * or not it did, so this cannot be used to discover who has an account. Only a malformed address is rejected
     * (that says nothing about any account). A per-account limit silently skips sending when requests pile up.
     */
    @Transactional
    public void request(String email, String requestedIp) {
        String normalised = emailPolicy.requireWellFormed(email, "email");
        UserAuth user = users.findByEmail(normalised).orElse(null);
        if (user == null || !user.isActive()) return;
        if (tokens.issuedWithin(user.getId(), EmailTokenPurpose.RESET_PASSWORD, Duration.ofHours(1)) >= PER_HOUR) {
            log.warn("Password reset skipped: too many requests userId={}", user.getId());
            return;
        }
        EmailTokenService.Issued issued = tokens.issue(user, EmailTokenPurpose.RESET_PASSWORD, null, requestedIp);
        mailer.sendPasswordReset(user, issued.rawToken());
        audit.record(user.getId(), user.getId(), user.getEmail(), "PASSWORD_RESET_REQUESTED", null);
    }

    /**
     * Sets a new password with a reset link. The password is checked first so a weak one doesn't use up the link.
     * On success the link is consumed, every session of the user is revoked and every other emailed link is retired
     * (a stolen session or a pending email change must not survive a reset), and a "password changed" notice goes to the address. Having used the link also proves control of the
     * inbox, so the address becomes verified.
     */
    @Transactional
    public void reset(String rawToken, String newPassword) {
        PasswordPolicy.problem(newPassword).ifPresent(problem -> {
            throw ApiException.invalid(problem, "newPassword", problem);
        });
        EmailToken token = tokens.redeem(rawToken, EmailTokenPurpose.RESET_PASSWORD)
                .orElseThrow(ApiException::invalidLink);
        UserAuth user = users.findById(token.getUserId()).orElseThrow(ApiException::invalidLink);
        if (!user.isActive()) throw ApiException.invalidLink();

        user.setPassword(encoder.encode(newPassword));
        user.markEmailVerified();
        users.saveAndFlush(user);
        sessions.revokeAllActiveForUser(user.getId(), RefreshTokenStatus.ACTIVE, RefreshTokenStatus.REVOKED,
                Instant.now());
        // Every kind, not just reset links: an intruder may have asked to move the account to their own address, and
        // that link would still take it over after the owner has chosen a new password.
        tokens.invalidateAll(user.getId());
        audit.record(user.getId(), user.getId(), user.getEmail(), "PASSWORD_RESET", null);
        mailer.sendPasswordChanged(user);
    }
}
