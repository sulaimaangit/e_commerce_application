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
import org.springframework.transaction.annotation.Transactional;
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

    /** Revokes every active session of a user (sign out everywhere). */
    @Modifying
    @Query("update RefreshTokenSession refreshToken "
            + "set refreshToken.status = :revoked, refreshToken.revokedAt = :revokedAt "
            + "where refreshToken.userId = :userId and refreshToken.status = :active")
    int revokeAllActiveForUser(@Param("userId") Long userId,
            @Param("active") RefreshTokenStatus active,
            @Param("revoked") RefreshTokenStatus revoked,
            @Param("revokedAt") Instant revokedAt);

    @Transactional
    @Modifying
    @Query("delete from RefreshTokenSession refreshToken where refreshToken.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);

    /** Revokes every active session of a user except one family (the caller's own session). */
    @Modifying
    @Query("update RefreshTokenSession refreshToken "
            + "set refreshToken.status = :revoked, refreshToken.revokedAt = :revokedAt "
            + "where refreshToken.userId = :userId and refreshToken.status = :active "
            + "and refreshToken.familyId <> :keepFamily")
    int revokeActiveForUserExceptFamily(@Param("userId") Long userId, @Param("keepFamily") UUID keepFamily,
            @Param("active") RefreshTokenStatus active,
            @Param("revoked") RefreshTokenStatus revoked,
            @Param("revokedAt") Instant revokedAt);
}
