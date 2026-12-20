package com.example.auth_service.repository;

import com.example.auth_service.entity.RefreshTokenSession;
import com.example.auth_service.entity.RefreshTokenStatus;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface RefreshTokenSessionRepo extends JpaRepository<RefreshTokenSession, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select refreshToken from RefreshTokenSession refreshToken "
            + "where refreshToken.tokenHash = :tokenHash")
    Optional<RefreshTokenSession> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Modifying
    @Query("update RefreshTokenSession refreshToken "
            + "set refreshToken.status = :revoked, refreshToken.revokedAt = :revokedAt "
            + "where refreshToken.familyId = :familyId and refreshToken.status = :active")
    int revokeActiveFamily(@Param("familyId") UUID familyId,
            @Param("active") RefreshTokenStatus active,
            @Param("revoked") RefreshTokenStatus revoked,
            @Param("revokedAt") Instant revokedAt);

    @Modifying
    @Query("update RefreshTokenSession refreshToken "
            + "set refreshToken.status = :revoked, refreshToken.revokedAt = :revokedAt "
            + "where refreshToken.tokenHash = :tokenHash and refreshToken.status = :active")
    int revokeActiveToken(@Param("tokenHash") String tokenHash,
            @Param("active") RefreshTokenStatus active,
            @Param("revoked") RefreshTokenStatus revoked,
            @Param("revokedAt") Instant revokedAt);
}
