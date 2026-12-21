package com.example.auth_service.controller;

import com.example.auth_service.dto.AddressRequest;
import com.example.auth_service.dto.AddressResponse;
import com.example.auth_service.dto.DeactivateRequest;
import com.example.auth_service.dto.EmailChangeRequest;
import com.example.auth_service.dto.PasswordChangeRequest;
import com.example.auth_service.dto.ProfileResponse;
import com.example.auth_service.dto.ProfileUpdateRequest;
import com.example.auth_service.service.AccountService;
import com.example.auth_service.service.AddressService;
import com.example.auth_service.support.IndianStates;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's own account. Every route needs authentication; none can reach another user's data. */
@RestController
@RequestMapping("/api/users")
public class AccountController {
    private final AccountService accounts;
    private final AddressService addresses;
    private final boolean cookieSecure;

    public AccountController(AccountService accounts, AddressService addresses,
            @Value("${app.auth.refresh-cookie.secure:false}") boolean cookieSecure) {
        this.accounts = accounts;
        this.addresses = addresses;
        this.cookieSecure = cookieSecure;
    }

    @GetMapping("/me")
    public ProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
        return accounts.profile(Callers.userId(jwt));
    }

    @PatchMapping("/me")
    public ProfileResponse update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ProfileUpdateRequest request) {
        return accounts.updateProfile(Callers.userId(jwt), request);
    }

    /**
     * Starts an email change: a confirmation link goes to the new address and the account keeps its current email
     * until it is clicked (see {@code POST /api/auth/confirm-email-change}).
     */
    @PostMapping("/me/email")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> changeEmail(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody EmailChangeRequest request, HttpServletRequest http) {
        accounts.requestEmailChange(Callers.userId(jwt), request, Callers.clientIp(http));
        return Map.of("message", "We've sent a confirmation link to the new address. Your email stays the same "
                + "until you click it.");
    }

    @PostMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PasswordChangeRequest request) {
        accounts.changePassword(Callers.userId(jwt), Callers.sessionId(jwt), request);
    }

    /** Soft delete. The browser's refresh cookie is cleared in the same response. */
    @DeleteMapping("/me")
    public ResponseEntity<Void> deactivate(@AuthenticationPrincipal Jwt jwt,
            @RequestBody(required = false) DeactivateRequest request) {
        accounts.deactivate(Callers.userId(jwt), request);
        ResponseCookie cleared = ResponseCookie.from("refreshToken", "").httpOnly(true).secure(cookieSecure)
                .sameSite("Strict").path("/api/auth").maxAge(Duration.ZERO).build();
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cleared.toString()).build();
    }

    @GetMapping("/me/addresses")
    public List<AddressResponse> addresses(@AuthenticationPrincipal Jwt jwt) {
        return addresses.list(Callers.userId(jwt));
    }

    @PostMapping("/me/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    public AddressResponse addAddress(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AddressRequest request) {
        return addresses.create(Callers.userId(jwt), request);
    }

    @PutMapping("/me/addresses/{id}")
    public AddressResponse updateAddress(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody AddressRequest request) {
        return addresses.update(Callers.userId(jwt), id, request);
    }

    @DeleteMapping("/me/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAddress(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        addresses.delete(Callers.userId(jwt), id);
    }

    @PostMapping("/me/addresses/{id}/default")
    public AddressResponse makeDefault(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return addresses.makeDefault(Callers.userId(jwt), id);
    }

    /** The states and union territories, so the address dropdown and the validation share one list. */
    @GetMapping("/states")
    public List<String> states() {
        return IndianStates.ALL;
    }
}
