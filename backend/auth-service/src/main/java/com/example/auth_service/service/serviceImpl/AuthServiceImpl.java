package com.example.auth_service.service.serviceImpl;

import org.springframework.beans.factory.annotation.Autowired;


import com.example.auth_service.service.AuthService;
import com.example.auth_service.dto.AuthResponse;
import com.example.auth_service.dto.LoginRequest;
import com.example.auth_service.dto.RegisterRequest;
import com.example.auth_service.dto.UserResponse;
import com.example.auth_service.entity.AuthProvider;
import com.example.auth_service.security.GoogleIdTokenVerifier;
import com.example.auth_service.exception.ApiException;
import com.example.auth_service.service.EmailVerificationService;
import com.example.auth_service.support.EmailPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.example.auth_service.entity.RefreshTokenSession;
import com.example.auth_service.entity.RefreshTokenStatus;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.repository.AuthRepo;
import com.example.auth_service.repository.RefreshTokenSessionRepo;
import com.example.auth_service.security.JwtService;
import com.example.auth_service.security.JwtService.RefreshTokenClaims;
import com.example.auth_service.service.RefreshTokenRevocationService;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.List;
import java.util.UUID;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthServiceImpl implements AuthService {
    static final String DEACTIVATED_MESSAGE = "This account has been deactivated";
    static final String GOOGLE_ONLY_MESSAGE = "This account was created with Google. Use Continue with Google, "
            + "or set a password from your account settings.";

private final AuthRepo authRepo;
    private final RefreshTokenSessionRepo refreshTokens;
    private final RefreshTokenRevocationService refreshTokenRevocationService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final GoogleIdTokenVerifier googleVerifier;
    private final EmailPolicy emailPolicy;
    private final EmailVerificationService verification;

    @Autowired
    public AuthServiceImpl(AuthRepo authRepo, RefreshTokenSessionRepo refreshTokens,
            RefreshTokenRevocationService refreshTokenRevocationService,
            PasswordEncoder passwordEncoder, JwtService jwtService, GoogleIdTokenVerifier googleVerifier,
            EmailPolicy emailPolicy, EmailVerificationService verification) {
        this.emailPolicy = emailPolicy;
        this.verification = verification;
        this.googleVerifier = googleVerifier;
        this.authRepo = authRepo;
        this.refreshTokens = refreshTokens;
        this.refreshTokenRevocationService = refreshTokenRevocationService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request, String requestedIp) {
        // trimmed, lower-cased, well-formed, at most 254 characters, not a disposable-mail domain
        String email = emailPolicy.requireAcceptable(request.email(), "email");
        if (authRepo.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("Email is already registered", "email", "Email is already registered");
        }

        UserAuth user = new UserAuth();
        user.setName(request.name().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.password()));

        user.setLastLoginAt(Instant.now());
        // starts unverified: the user is signed in right away but cannot order until the emailed link is used
        UserAuth savedUser = authRepo.save(user);
        verification.sendInitial(savedUser, requestedIp);
        return toAuthResponse(savedUser, UUID.randomUUID());
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        UserAuth user = authRepo.findByEmail(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));
        if (!user.hasPassword()) {
            // A Google-only account: there is no password to check, so say how to get in.
            if (!user.isActive()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, DEACTIVATED_MESSAGE);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, GOOGLE_ONLY_MESSAGE);
        }
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new BadCredentialsException("Invalid email or password");
        }
        if (!user.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, DEACTIVATED_MESSAGE);
        }
        user.setLastLoginAt(Instant.now());
        return toAuthResponse(user, UUID.randomUUID());
    }

    @Override
    @Transactional
    public AuthResponse loginWithGoogle(String idToken) {
        GoogleIdTokenVerifier.GoogleIdentity identity = googleVerifier.verify(idToken);
        UserAuth user = authRepo.findByGoogleSubject(identity.subject()).orElse(null);
        if (user == null) {
            user = authRepo.findByEmail(identity.email()).orElse(null);
            if (user != null) {
                if ("ROLE_ADMIN".equals(user.getRole())) {
                    // Whoever controls a Google address must never be able to enter an admin account through it.
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "Administrator accounts must sign in with their password");
                }
                if (user.getGoogleSubject() != null && !user.getGoogleSubject().equals(identity.subject())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "This email is already linked to a different Google account");
                }
                // The Google email is verified and matches this account's email: link instead of duplicating.
                user.setGoogleSubject(identity.subject());
                // Google only returns verified addresses (the verifier rejects the rest), so this also proves the inbox
                user.markEmailVerified();
                if (user.getAvatarUrl() == null) user.setAvatarUrl(safeAvatar(identity.pictureUrl()));
            } else {
                user = new UserAuth();
                user.setName(displayName(identity));
                user.setEmail(identity.email());
                user.setPassword(null);
                user.setRole("ROLE_USER"); // Google can only ever create ordinary customers
                user.setAuthProvider(AuthProvider.GOOGLE);
                user.setGoogleSubject(identity.subject());
                user.setAvatarUrl(safeAvatar(identity.pictureUrl()));
                user.markEmailVerified(); // Google's email_verified is trusted: no verification mail for these users
            }
        } else if ("ROLE_ADMIN".equals(user.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator accounts must sign in with their password");
        }
        if (!user.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, DEACTIVATED_MESSAGE);
        }
        user.setLastLoginAt(Instant.now());
        user = authRepo.save(user);
        return toAuthResponse(user, UUID.randomUUID());
    }

    private String displayName(GoogleIdTokenVerifier.GoogleIdentity identity) {
        String name = identity.name() == null ? "" : identity.name().trim();
        if (name.length() < 2) name = identity.email().substring(0, identity.email().indexOf('@'));
        return name.length() > 100 ? name.substring(0, 100) : name;
    }

    /** Only https image links are kept; anything else is dropped rather than stored. */
    private String safeAvatar(String url) {
        return url != null && url.startsWith("https://") && url.length() <= 1000 && url.indexOf(' ') < 0 ? url : null;
    }

    @Override
    @Transactional
    public AuthResponse refresh(String refreshToken) {
        RefreshTokenClaims claims = jwtService.extractRefreshClaims(refreshToken);
        String tokenHash = hashRefreshToken(refreshToken);
        RefreshTokenSession session = refreshTokens.findByTokenHashForUpdate(tokenHash)
                .orElse(null);
        if (session == null) {
            if (claims.familyId() != null || claims.expired()) {
                throw new BadCredentialsException("Invalid or expired refresh token");
            }
            UserAuth legacyUser = authRepo.findByEmail(normalizeEmail(claims.subject()))
                    .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));
            session = new RefreshTokenSession();
            session.setTokenHash(tokenHash);
            session.setFamilyId(UUID.randomUUID());
            session.setUserId(legacyUser.getId());
            session.setStatus(RefreshTokenStatus.ACTIVE);
            session.setExpiresAt(claims.expiresAt());
            session = refreshTokens.saveAndFlush(session);
        }
        if (session.getStatus() == RefreshTokenStatus.ROTATED) {
            refreshTokenRevocationService.revokeFamily(session.getFamilyId());
            throw new BadCredentialsException("Refresh token reuse detected");
        }
        if (claims.familyId() != null && !session.getFamilyId().equals(claims.familyId())) {
            throw new BadCredentialsException("Invalid refresh token");
        }
        if (session.getStatus() != RefreshTokenStatus.ACTIVE || claims.expired()
                || !session.getExpiresAt().isAfter(Instant.now())) {
            throw new BadCredentialsException("Invalid or expired refresh token");
        }

        UserAuth user = authRepo.findById(session.getUserId())
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));
        // The session row ties this token to the user. The email inside the token is not compared: it goes stale
        // when the user changes their email, and that must not end their session.
        if (!user.isActive()) {
            // Not revoked here: this transaction holds a lock on the session row, and deactivation already
            // revoked every session when it happened. The refresh is simply refused.
            throw new BadCredentialsException("Invalid or expired refresh token");
        }

        session.setStatus(RefreshTokenStatus.ROTATED);
        session.setRotatedAt(Instant.now());
        refreshTokens.save(session);
        return toAuthResponse(user, session.getFamilyId());
    }

    @Override
    public void logout(String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokenRevocationService.revokeToken(hashRefreshToken(refreshToken));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse currentUser(String email) {
        UserAuth user = authRepo.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return new AuthResponse(user.getId(), user.getName(), user.getEmail(), null, null, user.isEmailVerified());
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> allUsers(int page, int size) {
        return authRepo.findAll(PageRequest.of(page, size, Sort.by("id").ascending())).stream()
                .map(user -> new UserResponse(
                        user.getId(), user.getName(), user.getEmail(), user.getRole(), user.getCreatedAt()))
                .toList();
    }

    private AuthResponse toAuthResponse(UserAuth user, UUID familyId) {
        String refreshToken = jwtService.generateRefreshToken(user, familyId);
        RefreshTokenClaims claims = jwtService.extractRefreshClaims(refreshToken);
        RefreshTokenSession session = new RefreshTokenSession();
        session.setTokenHash(hashRefreshToken(refreshToken));
        session.setFamilyId(familyId);
        session.setUserId(user.getId());
        session.setStatus(RefreshTokenStatus.ACTIVE);
        session.setExpiresAt(claims.expiresAt());
        refreshTokens.save(session);
        return new AuthResponse(user.getId(), user.getName(), user.getEmail(),
                jwtService.generateAccessToken(user, familyId), refreshToken, user.isEmailVerified());
    }

    private String hashRefreshToken(String refreshToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(refreshToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
