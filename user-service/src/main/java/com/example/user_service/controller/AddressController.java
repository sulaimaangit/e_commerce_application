package com.example.user_service.controller;

import com.example.user_service.dto.AddressRequest;
import com.example.user_service.dto.AddressResponse;
import com.example.user_service.service.ProfileAddressService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me/addresses")
@RequiredArgsConstructor
public class AddressController {
    private final ProfileAddressService profileAddressService;

    @GetMapping
    public List<AddressResponse> getAddresses(Principal principal) {
        return profileAddressService.getAddresses(principal.getName()).stream().map(AddressResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AddressResponse create(Principal principal, @Valid @RequestBody AddressRequest request) {
        return AddressResponse.from(profileAddressService.createAddress(principal.getName(), request));
    }

    @PutMapping("/{addressId}")
    public AddressResponse update(Principal principal, @PathVariable Long addressId,
            @Valid @RequestBody AddressRequest request) {
        return AddressResponse.from(profileAddressService.updateAddress(principal.getName(), addressId, request));
    }

    @DeleteMapping("/{addressId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Principal principal, @PathVariable Long addressId) {
        profileAddressService.deleteAddress(principal.getName(), addressId);
    }
}
