package com.example.user_service.repository;

import com.example.user_service.entity.Address;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AddressRepository extends JpaRepository<Address, Long> {
    List<Address> findAllByProfileIdOrderByDefaultAddressDescIdAsc(Long profileId);
    Optional<Address> findByIdAndProfileId(Long id, Long profileId);
    boolean existsByProfileIdAndDefaultAddressTrue(Long profileId);
}
