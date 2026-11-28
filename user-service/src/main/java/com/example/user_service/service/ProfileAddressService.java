package com.example.user_service.service;

import com.example.user_service.dto.AddressRequest;
import com.example.user_service.dto.ProfileRequest;
import com.example.user_service.entity.Address;
import com.example.user_service.entity.UserProfile;
import java.util.List;

public interface ProfileAddressService {
    UserProfile getProfile(String subject);
    UserProfile saveProfile(String subject, ProfileRequest request);
    List<Address> getAddresses(String subject);
    Address createAddress(String subject, AddressRequest request);
    Address updateAddress(String subject, Long addressId, AddressRequest request);
    void deleteAddress(String subject, Long addressId);
}
