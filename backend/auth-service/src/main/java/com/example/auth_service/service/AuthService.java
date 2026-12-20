package com.example.auth_service.service;

import com.example.auth_service.dto.AuthResponse;
import com.example.auth_service.dto.LoginRequest;
import com.example.auth_service.dto.RegisterRequest;
import com.example.auth_service.dto.UserResponse;
import java.util.List;

public interface AuthService {

    AuthResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request);

    AuthResponse refresh(String refreshToken);

    void logout(String refreshToken);

    /** Signs in (or registers, or links) with a Google ID token; the result is the same as a password login. */
    AuthResponse loginWithGoogle(String idToken);

    AuthResponse currentUser(String email);

    List<UserResponse> allUsers(int page, int size);
}
