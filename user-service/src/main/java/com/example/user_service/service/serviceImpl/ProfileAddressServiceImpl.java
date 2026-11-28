package com.example.user_service.service.serviceImpl;

import com.example.user_service.dto.AddressRequest;
import com.example.user_service.dto.ProfileRequest;
import com.example.user_service.entity.Address;
import com.example.user_service.entity.UserProfile;
import com.example.user_service.repository.AddressRepository;
import com.example.user_service.repository.UserProfileRepository;
import com.example.user_service.service.ProfileAddressService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
@RequiredArgsConstructor
public class ProfileAddressServiceImpl implements ProfileAddressService {
    private final UserProfileRepository profileRepository;
    private final AddressRepository addressRepository;

    @Override
    @Transactional(readOnly = true)
    public UserProfile getProfile(String subject) {
        return profileRepository.findByAuthSubject(subject)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found"));
    }

    @Override
    public UserProfile saveProfile(String subject, ProfileRequest request) {
        UserProfile profile = profileRepository.findByAuthSubject(subject).orElseGet(UserProfile::new);
        profile.setAuthSubject(subject);
        profile.setDisplayName(request.displayName().trim());
        profile.setPhone(blankToNull(request.phone()));
        return profileRepository.save(profile);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Address> getAddresses(String subject) {
        UserProfile profile = getProfile(subject);
        return addressRepository.findAllByProfileIdOrderByDefaultAddressDescIdAsc(profile.getId());
    }

    @Override
    public Address createAddress(String subject, AddressRequest request) {
        UserProfile profile = getProfile(subject);
        Address address = new Address();
        address.setProfile(profile);
        apply(address, request);
        if (request.defaultAddress() || !addressRepository.existsByProfileIdAndDefaultAddressTrue(profile.getId())) {
            makeDefault(profile.getId(), null);
            address.setDefaultAddress(true);
        }
        return addressRepository.save(address);
    }

    @Override
    public Address updateAddress(String subject, Long addressId, AddressRequest request) {
        UserProfile profile = getProfile(subject);
        Address address = addressRepository.findByIdAndProfileId(addressId, profile.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Address not found"));
        apply(address, request);
        if (request.defaultAddress()) {
            makeDefault(profile.getId(), addressId);
        }
        return addressRepository.save(address);
    }

    @Override
    public void deleteAddress(String subject, Long addressId) {
        UserProfile profile = getProfile(subject);
        Address address = addressRepository.findByIdAndProfileId(addressId, profile.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Address not found"));
        addressRepository.delete(address);
    }

    private void makeDefault(Long profileId, Long exceptId) {
        for (Address existing : addressRepository.findAllByProfileIdOrderByDefaultAddressDescIdAsc(profileId)) {
            if (!existing.getId().equals(exceptId) && existing.isDefaultAddress()) {
                existing.setDefaultAddress(false);
            }
        }
    }

    private void apply(Address address, AddressRequest request) {
        address.setLabel(request.label().trim());
        address.setRecipientName(request.recipientName().trim());
        address.setLine1(request.line1().trim());
        address.setLine2(blankToNull(request.line2()));
        address.setCity(request.city().trim());
        address.setState(request.state().trim());
        address.setPostalCode(request.postalCode().trim());
        address.setCountry(request.country().trim().toUpperCase());
        address.setPhone(blankToNull(request.phone()));
        address.setDefaultAddress(request.defaultAddress());
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
