package com.example.auth_service.service.serviceImpl;

import org.springframework.beans.factory.annotation.Autowired;


import com.example.auth_service.service.AuthService;
import com.example.auth_service.dto.AuthResponse;
import com.example.auth_service.dto.LoginRequest;
import com.example.auth_service.dto.RegisterRequest;
import com.example.auth_service.dto.UserResponse;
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

    private final AuthRepo authRepo;
    private final RefreshTokenSessionRepo refreshTokens;
    private final RefreshTokenRevocationService refreshTokenRevocationService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    @Autowired
    public AuthServiceImpl(AuthRepo authRepo, RefreshTokenSessionRepo refreshTokens,
            RefreshTokenRevocationService refreshTokenRevocationService,
            PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.authRepo = authRepo;
        this.refreshTokens = refreshTokens;
        this.refreshTokenRevocationService = refreshTokenRevocationService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (authRepo.existsByEmail(email)) {
            throw new IllegalArgumentException("Email is already registered");
        }

        UserAuth user = new UserAuth();
        user.setName(request.name().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.password()));

        UserAuth savedUser = authRepo.save(user);
        return toAuthResponse(savedUser, UUID.randomUUID());
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        UserAuth user = authRepo.findByEmail(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        return toAuthResponse(user, UUID.randomUUID());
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
        if (!user.getEmail().equalsIgnoreCase(claims.subject())) {
            throw new BadCredentialsException("Invalid refresh token");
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
        return new AuthResponse(user.getId(), user.getName(), user.getEmail(), null, null);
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
                jwtService.generateAccessToken(user), refreshToken);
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
