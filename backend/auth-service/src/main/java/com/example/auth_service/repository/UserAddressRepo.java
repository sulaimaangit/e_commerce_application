package com.example.auth_service.repository;

import com.example.auth_service.entity.UserAddress;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAddressRepo extends JpaRepository<UserAddress, Long> {
    List<UserAddress> findByUserIdOrderByDefaultAddressDescCreatedAtDescIdDesc(Long userId);

    Optional<UserAddress> findByIdAndUserId(Long id, Long userId);

    long countByUserId(Long userId);

    Optional<UserAddress> findFirstByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    Optional<UserAddress> findByUserIdAndDefaultAddressTrue(Long userId);
}
