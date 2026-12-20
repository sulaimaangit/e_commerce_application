package com.example.auth_service.repository;

import com.example.auth_service.entity.AccountStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.example.auth_service.entity.UserAuth;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthRepo extends JpaRepository<UserAuth, Long>, JpaSpecificationExecutor<UserAuth> {
    boolean existsByEmailIgnoreCase(String email);

    /** Serialises changes that depend on counting a user's other rows (address limit, last admin). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserAuth u where u.id = :id")
    Optional<UserAuth> findByIdForUpdate(@Param("id") Long id);

    long countByRoleAndStatus(String role, AccountStatus status);


    Optional<UserAuth> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<UserAuth> findByGoogleSubject(String googleSubject);
}
