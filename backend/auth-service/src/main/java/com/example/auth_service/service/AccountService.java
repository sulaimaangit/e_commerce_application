package com.example.auth_service.service;

import com.example.auth_service.dto.DeactivateRequest;
import com.example.auth_service.dto.EmailChangeRequest;
import com.example.auth_service.dto.PasswordChangeRequest;
import com.example.auth_service.dto.ProfileResponse;
import com.example.auth_service.dto.ProfileUpdateRequest;
import com.example.auth_service.entity.AccountStatus;
import com.example.auth_service.entity.EmailToken;
import com.example.auth_service.entity.EmailTokenPurpose;
import com.example.auth_service.entity.RefreshTokenStatus;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.exception.ApiException;
import com.example.auth_service.mail.AccountMailer;
import com.example.auth_service.repository.AuthRepo;
import com.example.auth_service.repository.RefreshTokenSessionRepo;
import com.example.auth_service.security.JwtService;
import com.example.auth_service.support.EmailPolicy;
import com.example.auth_service.support.PasswordPolicy;
import com.example.auth_service.support.PhoneNumbers;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything a signed-in user can change about their own account. Users are identified by the id in their token,
 * not by email, so a session keeps working right after the email is changed.
 *
 * <p>Wrong-password style failures are 400 with a field error and never 401: the SPA reads 401 as "session expired".
 */
@Service
@Transactional
public class AccountService {
    static final String DEACTIVATED = "This account has been deactivated";
    private final AuthRepo users;
    private final RefreshTokenSessionRepo sessions;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final AuditService audit;
    private final EmailTokenService tokens;
    private final AccountMailer mailer;
    private final EmailPolicy emailPolicy;
    private final EmailOwnership emailOwnership;
    private final PasswordAttemptLimiter attempts;
    private final String bootstrapEmail;

    public AccountService(AuthRepo users, RefreshTokenSessionRepo sessions, PasswordEncoder encoder, JwtService jwt,
            AuditService audit, EmailTokenService tokens, AccountMailer mailer, EmailPolicy emailPolicy,
            EmailOwnership emailOwnership, PasswordAttemptLimiter attempts,
            @Value("${app.bootstrap-admin.email:}") String bootstrapEmail) {
        this.emailOwnership = emailOwnership;
        this.attempts = attempts;
        this.tokens = tokens;
        this.mailer = mailer;
        this.emailPolicy = emailPolicy;
        this.users = users;
        this.sessions = sessions;
        this.encoder = encoder;
        this.jwt = jwt;
        this.audit = audit;
        this.bootstrapEmail = bootstrapEmail == null ? "" : bootstrapEmail.trim().toLowerCase(Locale.ROOT);
    }

    /** The account behind a token, or 403 if it has been deactivated since the token was issued. */
    @Transactional(readOnly = true)
    public UserAuth requireActive(Long userId) {
        UserAuth user = users.findById(userId).orElseThrow(() -> ApiException.notFound("Account not found"));
        if (!user.isActive()) throw ApiException.forbidden(DEACTIVATED);
        return user;
    }

    @Transactional(readOnly = true)
    public ProfileResponse profile(Long userId) {
        return ProfileResponse.from(requireActive(userId));
    }

    public ProfileResponse updateProfile(Long userId, ProfileUpdateRequest request) {
        UserAuth user = requireActive(userId);
        if (request.version() != null && !request.version().equals(user.getVersion())) {
            throw ApiException.conflict("Your profile was changed elsewhere. Reload it and try again.");
        }
        List<com.example.auth_service.exception.ApiErrorResponse.FieldError> problems = new ArrayList<>();
        String name = request.name().trim();
        if (name.length() < 2) {
            problems.add(new com.example.auth_service.exception.ApiErrorResponse.FieldError("name", "Name must be 2 to 100 characters"));
        }
        String phone = null;
        if (request.phone() != null && !request.phone().isBlank()) {
            phone = PhoneNumbers.normalise(request.phone()).orElse(null);
            if (phone == null) {
                problems.add(new com.example.auth_service.exception.ApiErrorResponse.FieldError("phone",
                        "Enter a 10-digit Indian mobile number starting with 6, 7, 8 or 9"));
            }
        }
        String avatar = blankToNull(request.avatarUrl());
        if (avatar != null && !validAvatar(avatar)) {
            problems.add(new com.example.auth_service.exception.ApiErrorResponse.FieldError("avatarUrl", "Use a link that starts with https://"));
        }
        if (!problems.isEmpty()) throw ApiException.invalid("Validation failed", problems);

        List<String> changed = new ArrayList<>();
        if (!name.equals(user.getName())) changed.add("name");
        if (!java.util.Objects.equals(phone, user.getPhone())) changed.add("phone");
        if (!java.util.Objects.equals(avatar, user.getAvatarUrl())) changed.add("avatar");
        user.setName(name);
        user.setPhone(phone);
        user.setAvatarUrl(avatar);
        users.saveAndFlush(user); // a concurrent edit fails here (optimistic lock) and becomes a 409
        if (!changed.isEmpty()) audit.record(userId, userId, user.getEmail(), "PROFILE_UPDATED", "Changed: " + String.join(", ", changed));
        return ProfileResponse.from(user);
    }

    /**
     * Starts an email change. The password is confirmed, then a confirmation link goes to the NEW address and a
     * heads-up to the old one. Nothing changes until the link is clicked, and the old address keeps working until
     * then. Asking again replaces the earlier pending link.
     *
     * <p>Note that orders, carts and payments in other services are keyed by email, so history made under the old
     * address is not carried over once the change is confirmed.
     */
    public void requestEmailChange(Long userId, EmailChangeRequest request, String requestedIp) {
        UserAuth user = requireActive(userId);
        if (!user.hasPassword()) {
            throw ApiException.forbidden("This account signs in with Google, so its email can't be changed here");
        }
        if (user.getEmail().equalsIgnoreCase(bootstrapEmail)) {
            throw ApiException.forbidden("The administrator email is set by server configuration and can't be changed here");
        }
        requirePassword(user, request.currentPassword(), "currentPassword");
        String newEmail = emailPolicy.requireAcceptable(request.newEmail(), "newEmail");
        if (newEmail.equals(user.getEmail())) {
            throw ApiException.invalid("That is already your email address", "newEmail", "That is already your email address");
        }
        if (!emailOwnership.available(newEmail, userId)) {
            throw ApiException.conflict("An account with this email already exists", "newEmail",
                    "An account with this email already exists");
        }
        EmailTokenService.Issued issued = tokens.issue(user, EmailTokenPurpose.CHANGE_EMAIL, newEmail, requestedIp);
        mailer.sendConfirmNewEmail(user, newEmail, issued.rawToken());
        mailer.sendEmailChangeRequested(user, newEmail);
        audit.record(userId, userId, user.getEmail(), "EMAIL_CHANGE_REQUESTED", "To: " + newEmail);
    }

    /**
     * Completes an email change from the link sent to the new address. The new address is checked again (someone may
     * have registered it meanwhile). The link proves control of the new inbox, so the address becomes verified, and
     * every session ends: the access tokens carry the old email, so everyone signs in again with the new one.
     */
    public String confirmEmailChange(String rawToken) {
        EmailToken token = tokens.redeem(rawToken, EmailTokenPurpose.CHANGE_EMAIL).orElseThrow(ApiException::invalidLink);
        UserAuth user = users.findByIdForUpdate(token.getUserId()).orElseThrow(ApiException::invalidLink);
        if (!user.isActive() || token.getNewEmail() == null) throw ApiException.invalidLink();
        if (user.getEmail().equalsIgnoreCase(bootstrapEmail)) throw ApiException.invalidLink();
        String newEmail = token.getNewEmail();
        if (!emailOwnership.available(newEmail, user.getId())) {
            throw ApiException.conflict("An account with this email already exists");
        }
        String oldEmail = user.getEmail();
        user.setEmail(newEmail);
        user.markEmailVerified();
        users.saveAndFlush(user);
        emailOwnership.moved(user.getId(), oldEmail, newEmail); // nobody else may register the old address
        tokens.invalidateAll(user.getId()); // including reset links sitting in the old inbox
        revokeOtherSessions(user.getId(), null);
        audit.record(user.getId(), user.getId(), newEmail, "EMAIL_CHANGED", oldEmail + " -> " + newEmail);
        return newEmail;
    }

    public void changePassword(Long userId, UUID sessionId, PasswordChangeRequest request) {
        UserAuth user = requireActive(userId);
        boolean hadPassword = user.hasPassword();
        if (hadPassword) requirePassword(user, request.currentPassword(), "currentPassword");
        PasswordPolicy.problem(request.newPassword()).ifPresent(problem -> {
            throw ApiException.invalid(problem, "newPassword", problem);
        });
        if (hadPassword && encoder.matches(request.newPassword(), user.getPassword())) {
            throw ApiException.invalid("Choose a password different from your current one", "newPassword",
                    "Choose a password different from your current one");
        }
        user.setPassword(encoder.encode(request.newPassword()));
        users.saveAndFlush(user);
        revokeOtherSessions(userId, sessionId);
        // the "email change requested" notice tells the owner to change their password: that has to stop the change
        tokens.invalidateOutstanding(userId, EmailTokenPurpose.CHANGE_EMAIL);
        tokens.invalidateOutstanding(userId, EmailTokenPurpose.RESET_PASSWORD);
        audit.record(userId, userId, user.getEmail(), hadPassword ? "PASSWORD_CHANGED" : "PASSWORD_SET", null);
        mailer.sendPasswordChanged(user);
    }

    /** Soft delete: the account, its orders and payments stay; it can no longer sign in and every session ends. */
    public void deactivate(Long userId, DeactivateRequest request) {
        UserAuth user = users.findByIdForUpdate(userId).orElseThrow(() -> ApiException.notFound("Account not found"));
        if (!user.isActive()) throw ApiException.forbidden(DEACTIVATED);
        if (user.getEmail().equalsIgnoreCase(bootstrapEmail)) {
            throw ApiException.forbidden("The administrator account can't be deactivated");
        }
        if ("ROLE_ADMIN".equals(user.getRole()) && users.countByRoleAndStatus("ROLE_ADMIN", AccountStatus.ACTIVE) <= 1) {
            throw ApiException.forbidden("You are the last active administrator and can't deactivate yourself");
        }
        if (user.hasPassword()) {
            requirePassword(user, request == null ? null : request.password(), "password");
        } else if (request == null || request.confirmEmail() == null
                || !request.confirmEmail().trim().equalsIgnoreCase(user.getEmail())) {
            throw ApiException.invalid("Type your email address to confirm", "confirmEmail",
                    "Type your email address exactly to confirm");
        }
        user.setStatus(AccountStatus.DEACTIVATED);
        user.setDeactivatedAt(Instant.now());
        users.saveAndFlush(user);
        sessions.revokeAllActiveForUser(userId, RefreshTokenStatus.ACTIVE, RefreshTokenStatus.REVOKED, Instant.now());
        tokens.invalidateAll(userId);
        audit.record(userId, userId, user.getEmail(), "SELF_DEACTIVATED", null);
    }

    /** Limited like sign-in, so a stolen access token is no way to guess the password behind it. */
    private void requirePassword(UserAuth user, String supplied, String field) {
        if (supplied != null && !supplied.isEmpty()) {
            String account = "user-" + user.getId();
            attempts.attempt(account, "signed-in");
            if (encoder.matches(supplied, user.getPassword())) {
                attempts.succeeded(account, "signed-in");
                return;
            }
        }
        throw ApiException.invalid("Password is incorrect", field, "Password is incorrect");
    }

    /** Ends every other session. Without a session id (a token from before this feature) it ends them all. */
    private void revokeOtherSessions(Long userId, UUID keepFamily) {
        Instant now = Instant.now();
        if (keepFamily == null) {
            sessions.revokeAllActiveForUser(userId, RefreshTokenStatus.ACTIVE, RefreshTokenStatus.REVOKED, now);
        } else {
            sessions.revokeActiveForUserExceptFamily(userId, keepFamily, RefreshTokenStatus.ACTIVE,
                    RefreshTokenStatus.REVOKED, now);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static boolean validAvatar(String url) {
        if (url.length() > 1000 || url.chars().anyMatch(Character::isWhitespace)) return false;
        try {
            URI uri = URI.create(url);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && !uri.getHost().isBlank();
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
