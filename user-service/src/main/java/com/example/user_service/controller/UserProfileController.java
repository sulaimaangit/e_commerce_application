package com.example.user_service.controller;

import com.example.user_service.dto.ProfileRequest;
import com.example.user_service.dto.ProfileResponse;
import com.example.user_service.service.ProfileAddressService;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me")
@RequiredArgsConstructor
public class UserProfileController {
    private final ProfileAddressService profileAddressService;

    @GetMapping
    public ProfileResponse getProfile(Principal principal) {
        return ProfileResponse.from(profileAddressService.getProfile(principal.getName()));
    }

    @PutMapping
    public ProfileResponse saveProfile(Principal principal, @Valid @RequestBody ProfileRequest request) {
        return ProfileResponse.from(profileAddressService.saveProfile(principal.getName(), request));
    }
}
