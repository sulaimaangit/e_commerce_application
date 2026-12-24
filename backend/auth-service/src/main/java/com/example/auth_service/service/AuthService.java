package com.example.auth_service.service;

import com.example.auth_service.dto.AuthResponse;
import com.example.auth_service.dto.LoginRequest;
import com.example.auth_service.dto.RegisterRequest;
import com.example.auth_service.dto.UserResponse;
import java.util.List;

public interface AuthService {

    /** Creates an unverified account and e-mails a verification link. {@code requestedIp} is only recorded. */
    AuthResponse register(RegisterRequest request, String requestedIp);

    default AuthResponse register(RegisterRequest request) {
        return register(request, null);
    }

    /** {@code clientIp} separates one client's failed attempts from another's (see PasswordAttemptLimiter). */
    AuthResponse login(LoginRequest request, String clientIp);

    AuthResponse refresh(String refreshToken);

    void logout(String refreshToken);

    /** Signs in (or registers, or links) with a Google ID token; the result is the same as a password login. */
    AuthResponse loginWithGoogle(String idToken);

    AuthResponse currentUser(String email);

    List<UserResponse> allUsers(int page, int size);
}
