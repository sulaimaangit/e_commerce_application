package com.example.auth_service.controller;

import com.example.auth_service.dto.AuthResponse;
import com.example.auth_service.dto.ForgotPasswordRequest;
import com.example.auth_service.dto.ResetPasswordRequest;
import com.example.auth_service.dto.TokenRequest;
import com.example.auth_service.service.AccountService;
import com.example.auth_service.service.EmailVerificationService;
import com.example.auth_service.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import com.example.auth_service.dto.AuthTokenResponse;
import com.example.auth_service.dto.GoogleLoginRequest;
import com.example.auth_service.dto.AuthConfigResponse;
import com.example.auth_service.security.GoogleIdTokenVerifier;
import com.example.auth_service.dto.LoginRequest;
import com.example.auth_service.dto.RefreshRequest;
import com.example.auth_service.dto.RegisterRequest;
import com.example.auth_service.dto.UserResponse;
import com.example.auth_service.service.AuthService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final String REFRESH_COOKIE = "refreshToken";
    private static final String REFRESH_COOKIE_PATH = "/api/auth";
    private final AuthService authService;
    private final boolean refreshCookieEnabled;
    private final boolean refreshCookieSecure;
    private final long refreshExpirationMillis;
    private final GoogleIdTokenVerifier googleVerifier;
    private final String googleClientId;
    private final EmailVerificationService verification;
    private final PasswordResetService passwordReset;
    private final AccountService accounts;

    public AuthController(AuthService authService,
            @Value("${app.auth.refresh-cookie.enabled:true}") boolean refreshCookieEnabled,
            @Value("${app.auth.refresh-cookie.secure:false}") boolean refreshCookieSecure,
            @Value("${app.jwt.refresh-expiration-ms}") long refreshExpirationMillis,
            GoogleIdTokenVerifier googleVerifier,
            @Value("${app.google.client-id:}") String googleClientId,
            EmailVerificationService verification, PasswordResetService passwordReset, AccountService accounts) {
        this.verification = verification;
        this.passwordReset = passwordReset;
        this.accounts = accounts;
        this.authService = authService;
        this.googleVerifier = googleVerifier;
        this.googleClientId = googleClientId == null ? "" : googleClientId.trim();
        this.refreshCookieEnabled = refreshCookieEnabled;
        this.refreshCookieSecure = refreshCookieSecure;
        this.refreshExpirationMillis = refreshExpirationMillis;
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        return authenticationResponse(authService.register(request, Callers.clientIp(http)), HttpStatus.CREATED);
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return authenticationResponse(authService.login(request, Callers.clientIp(http)), HttpStatus.OK);
    }

    @PostMapping("/google")
    public ResponseEntity<?> google(@Valid @RequestBody GoogleLoginRequest request) {
        return authenticationResponse(authService.loginWithGoogle(request.idToken()), HttpStatus.OK);
    }

    /** Public sign-in options, so the page knows whether to offer Google and with which client id. */
    @GetMapping("/config")
    public AuthConfigResponse config() {
        return new AuthConfigResponse(googleVerifier.configured(), googleClientId);
    }

    /** Redeems the link from the verification email. Public: it is opened from an email, often in a new browser. */
    @PostMapping("/verify-email")
    public Map<String, Object> verifyEmail(@Valid @RequestBody TokenRequest request) {
        var result = verification.verify(request.token());
        return Map.of("verified", true, "email", result.email());
    }

    /** Sends the signed-in user another verification email (at most one a minute and five a day). */
    @PostMapping("/resend-verification")
    public Map<String, Object> resendVerification(@AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
        var result = verification.resend(Callers.userId(jwt), Callers.clientIp(http));
        return Map.of("alreadyVerified", result.alreadyVerified(), "cooldownSeconds", result.cooldownSeconds());
    }

    /** Always the same 200, whether or not the address has an account. */
    @PostMapping("/forgot-password")
    public Map<String, String> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest http) {
        passwordReset.request(request.email(), Callers.clientIp(http));
        return Map.of("message", "If an account exists for that email address, we've sent a link to reset the "
                + "password. It expires in 30 minutes.");
    }

    @PostMapping("/reset-password")
    public Map<String, String> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordReset.reset(request.token(), request.newPassword());
        return Map.of("message", "Your password has been changed. Sign in with your new password.");
    }

    /** Completes an email change from the link sent to the new address. */
    @PostMapping("/confirm-email-change")
    public Map<String, String> confirmEmailChange(@Valid @RequestBody TokenRequest request) {
        return Map.of("email", accounts.confirmEmailChange(request.token()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String cookieToken,
            @RequestHeader(name = "X-Requested-With", required = false) String requestedWith,
            @Valid @RequestBody(required = false) RefreshRequest request) {
        String refreshToken;
        if (refreshCookieEnabled) {
            if (!"XMLHttpRequest".equals(requestedWith)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Refresh requests require the X-Requested-With header");
            }
            refreshToken = cookieToken;
        } else {
            refreshToken = request == null ? null : request.refreshToken();
        }
        return authenticationResponse(authService.refresh(refreshToken), HttpStatus.OK);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = REFRESH_COOKIE, required = false) String cookieToken,
            @Valid @RequestBody(required = false) RefreshRequest request) {
        String refreshToken = refreshCookieEnabled || request == null ? cookieToken : request.refreshToken();
        authService.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, clearedRefreshCookie().toString())
                .build();
    }

    @GetMapping("/me")
    public AuthResponse me(Principal principal) {
        return authService.currentUser(principal.getName());
    }

    @GetMapping("/users")
    public List<UserResponse> allUsers(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        validatePage(page, size);
        return authService.allUsers(page, size);
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Page must be non-negative and size must be between 1 and 100");
        }
    }

    private ResponseEntity<?> authenticationResponse(AuthResponse response, HttpStatus status) {
        Object body = refreshCookieEnabled
                ? new AuthTokenResponse(response.id(), response.name(), response.email(), response.token(),
                        response.emailVerified())
                : response;
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(status);
        if (refreshCookieEnabled) {
            builder.header(HttpHeaders.SET_COOKIE, refreshCookie(response.refreshToken()).toString());
        }
        return builder.body(body);
    }

    private ResponseCookie refreshCookie(String value) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(refreshCookieSecure)
                .sameSite("Strict")
                .path(REFRESH_COOKIE_PATH)
                .maxAge(Duration.ofMillis(refreshExpirationMillis))
                .build();
    }

    private ResponseCookie clearedRefreshCookie() {
        return ResponseCookie.from(REFRESH_COOKIE, "")
                .httpOnly(true)
                .secure(refreshCookieSecure)
                .sameSite("Strict")
                .path(REFRESH_COOKIE_PATH)
                .maxAge(Duration.ZERO)
                .build();
    }
}
