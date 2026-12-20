package com.example.auth_service.service;

import com.example.auth_service.dto.AddressRequest;
import com.example.auth_service.dto.AddressResponse;
import com.example.auth_service.entity.UserAddress;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.exception.ApiErrorResponse.FieldError;
import com.example.auth_service.exception.ApiException;
import com.example.auth_service.repository.AuthRepo;
import com.example.auth_service.repository.UserAddressRepo;
import com.example.auth_service.support.IndianStates;
import com.example.auth_service.support.PhoneNumbers;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A user's saved delivery addresses: at most 10, exactly one default, and never anyone else's. */
@Service
@RequiredArgsConstructor
@Transactional
public class AddressService {
    public static final int MAX_ADDRESSES = 10;
    private final AuthRepo users;
    private final UserAddressRepo addresses;
    private final AccountService accounts;

    @Transactional(readOnly = true)
    public List<AddressResponse> list(Long userId) {
        accounts.requireActive(userId);
        return addresses.findByUserIdOrderByDefaultAddressDescCreatedAtDescIdDesc(userId).stream()
                .map(AddressResponse::from).toList();
    }

    public AddressResponse create(Long userId, AddressRequest request) {
        lockUser(userId); // serialises concurrent creates so the limit cannot be exceeded
        Cleaned cleaned = clean(request);
        long existing = addresses.countByUserId(userId);
        if (existing >= MAX_ADDRESSES) {
            throw ApiException.conflict("You can save up to " + MAX_ADDRESSES + " addresses. Delete one to add another.");
        }
        boolean makeDefault = existing == 0 || Boolean.TRUE.equals(request.isDefault());
        if (makeDefault && existing > 0) clearDefault(userId);
        UserAddress address = new UserAddress();
        address.setUserId(userId);
        cleaned.applyTo(address);
        address.setDefaultAddress(makeDefault);
        return AddressResponse.from(addresses.saveAndFlush(address));
    }

    public AddressResponse update(Long userId, Long id, AddressRequest request) {
        lockUser(userId);
        UserAddress address = owned(userId, id);
        clean(request).applyTo(address);
        if (Boolean.TRUE.equals(request.isDefault()) && !address.isDefaultAddress()) {
            clearDefault(userId);
            address.setDefaultAddress(true);
        } // a PUT never leaves the user without a default, so isDefault=false changes nothing
        return AddressResponse.from(addresses.saveAndFlush(address));
    }

    public void delete(Long userId, Long id) {
        lockUser(userId);
        UserAddress address = owned(userId, id);
        boolean wasDefault = address.isDefaultAddress();
        addresses.delete(address);
        addresses.flush();
        if (wasDefault) {
            addresses.findFirstByUserIdOrderByCreatedAtDescIdDesc(userId).ifPresent(next -> {
                next.setDefaultAddress(true);
                addresses.saveAndFlush(next);
            });
        }
    }

    public AddressResponse makeDefault(Long userId, Long id) {
        lockUser(userId);
        UserAddress address = owned(userId, id);
        if (!address.isDefaultAddress()) {
            clearDefault(userId);
            address.setDefaultAddress(true);
            addresses.saveAndFlush(address);
        }
        return AddressResponse.from(address);
    }

    private UserAuth lockUser(Long userId) {
        UserAuth user = users.findByIdForUpdate(userId).orElseThrow(() -> ApiException.notFound("Account not found"));
        if (!user.isActive()) throw ApiException.forbidden(AccountService.DEACTIVATED);
        return user;
    }

    /** Someone else's address looks exactly like one that does not exist. */
    private UserAddress owned(Long userId, Long id) {
        return addresses.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Address not found"));
    }

    private void clearDefault(Long userId) {
        addresses.findByUserIdAndDefaultAddressTrue(userId).ifPresent(current -> {
            current.setDefaultAddress(false);
            addresses.saveAndFlush(current); // before the new default is stored, so the unique index never trips
        });
    }

    private Cleaned clean(AddressRequest r) {
        List<FieldError> problems = new ArrayList<>();
        String phone = PhoneNumbers.normalise(r.phone()).orElse(null);
        if (phone == null) problems.add(new FieldError("phone", "Enter a 10-digit Indian mobile number starting with 6, 7, 8 or 9"));
        String state = IndianStates.canonical(r.state()).orElse(null);
        if (state == null) problems.add(new FieldError("state", "Choose a state or union territory from the list"));
        String pin = r.pincode() == null ? "" : r.pincode().trim();
        if (!pin.matches("[1-9][0-9]{5}")) problems.add(new FieldError("pincode", "Enter a 6-digit PIN code that does not start with 0"));
        String label = r.label().trim();
        if (label.isEmpty()) problems.add(new FieldError("label", "Give the address a label"));
        String recipient = r.recipientName().trim();
        if (recipient.length() < 2) problems.add(new FieldError("recipientName", "Name must be 2 to 100 characters"));
        String line1 = r.line1().trim();
        if (line1.isEmpty()) problems.add(new FieldError("line1", "Address is required"));
        String city = r.city().trim();
        if (city.isEmpty()) problems.add(new FieldError("city", "City is required"));
        if (!problems.isEmpty()) throw ApiException.invalid("Validation failed", problems);
        return new Cleaned(label, recipient, phone, line1, blank(r.line2()), blank(r.landmark()), city, state, pin);
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record Cleaned(String label, String recipient, String phone, String line1, String line2, String landmark,
            String city, String state, String pincode) {
        void applyTo(UserAddress a) {
            a.setLabel(label);
            a.setRecipientName(recipient);
            a.setPhone(phone);
            a.setLine1(line1);
            a.setLine2(line2);
            a.setLandmark(landmark);
            a.setCity(city);
            a.setState(state);
            a.setPincode(pincode);
        }
    }
}
