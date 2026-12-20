package com.example.auth_service.controller;

import com.example.auth_service.dto.AdminUserDetail;
import com.example.auth_service.dto.AdminUserPage;
import com.example.auth_service.dto.AdminUserSummary;
import com.example.auth_service.dto.AdminUserUpdateRequest;
import com.example.auth_service.service.AdminUserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** ROLE_ADMIN only (enforced in the security config for /api/users and /api/users/{id}/**). */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class AdminUserController {
    private final AdminUserService adminUsers;

    @GetMapping
    public AdminUserPage list(@RequestParam(required = false) String q, @RequestParam(required = false) String role,
            @RequestParam(required = false) String status, @RequestParam(required = false) String provider,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return adminUsers.search(q, role, status, provider, page, size);
    }

    @GetMapping("/{id}")
    public AdminUserDetail detail(@PathVariable Long id) {
        return adminUsers.detail(id);
    }

    @PatchMapping("/{id}")
    public AdminUserDetail update(@AuthenticationPrincipal Jwt admin, @PathVariable Long id,
            @Valid @RequestBody AdminUserUpdateRequest request) {
        return adminUsers.update(id, request, Callers.userId(admin));
    }

    @PostMapping("/{id}/activate")
    public AdminUserSummary activate(@AuthenticationPrincipal Jwt admin, @PathVariable Long id) {
        return adminUsers.activate(id, Callers.userId(admin));
    }

    @PostMapping("/{id}/deactivate")
    public AdminUserSummary deactivate(@AuthenticationPrincipal Jwt admin, @PathVariable Long id) {
        return adminUsers.deactivate(id, Callers.userId(admin));
    }
}
