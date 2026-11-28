package com.example.user_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.user_service.dto.ProfileRequest;
import com.example.user_service.entity.UserProfile;
import com.example.user_service.repository.AddressRepository;
import com.example.user_service.repository.UserProfileRepository;
import com.example.user_service.service.serviceImpl.ProfileAddressServiceImpl;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProfileAddressServiceUnitTest {
    @Mock UserProfileRepository profileRepository;
    @Mock AddressRepository addressRepository;
    @InjectMocks ProfileAddressServiceImpl profileAddressService;

    @Test
    void profileIsUpsertedForAuthenticatedSubject() {
        when(profileRepository.findByAuthSubject("person@example.com")).thenReturn(Optional.empty());
        when(profileRepository.save(any(UserProfile.class))).thenAnswer(invocation -> {
            UserProfile profile = invocation.getArgument(0);
            profile.setId(10L);
            return profile;
        });

        UserProfile saved = profileAddressService.saveProfile("person@example.com",
                new ProfileRequest(" Person ", " +1 555 0100 "));

        assertThat(saved.getAuthSubject()).isEqualTo("person@example.com");
        assertThat(saved.getDisplayName()).isEqualTo("Person");
        assertThat(saved.getPhone()).isEqualTo("+1 555 0100");
        verify(profileRepository).save(any(UserProfile.class));
    }
}
