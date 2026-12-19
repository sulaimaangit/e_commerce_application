package com.example.auth_service.service.serviceImpl;

import org.springframework.beans.factory.annotation.Autowired;


import com.example.auth_service.service.AuthService;
import com.example.auth_service.dto.AuthResponse;
import com.example.auth_service.dto.LoginRequest;
import com.example.auth_service.dto.RegisterRequest;
import com.example.auth_service.dto.UserResponse;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.repository.AuthRepo;
import com.example.auth_service.security.JwtService;
import java.util.Locale;
import java.util.List;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthServiceImpl implements AuthService {

    private final AuthRepo authRepo;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    @Autowired
    public AuthServiceImpl(AuthRepo authRepo, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.authRepo = authRepo;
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
        return toAuthResponse(savedUser);
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        UserAuth user = authRepo.findByEmail(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        return toAuthResponse(user);
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse refresh(String refreshToken) {
        String email = jwtService.extractRefreshUsername(refreshToken);
        UserAuth user = authRepo.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return toAuthResponse(user);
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

    private AuthResponse toAuthResponse(UserAuth user) {
        return new AuthResponse(user.getId(), user.getName(), user.getEmail(),
                jwtService.generateAccessToken(user), jwtService.generateRefreshToken(user));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
