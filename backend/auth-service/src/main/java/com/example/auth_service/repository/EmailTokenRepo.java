package com.example.auth_service.repository;

import com.example.auth_service.entity.EmailToken;
import com.example.auth_service.entity.EmailTokenPurpose;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailTokenRepo extends JpaRepository<EmailToken, Long> {

    Optional<EmailToken> findByTokenHash(String tokenHash);

    /**
     * Claims a token in one statement. Two requests presenting the same link at the same moment cannot both
     * succeed: only one UPDATE matches the row while it is still unused and unexpired.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update EmailToken t set t.usedAt = :now
            where t.tokenHash = :hash and t.purpose = :purpose and t.usedAt is null and t.expiresAt > :now
            """)
    int claim(@Param("hash") String hash, @Param("purpose") EmailTokenPurpose purpose, @Param("now") Instant now);

    /** Retires every still-usable token of one kind for a user (a new link replaces the older ones). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update EmailToken t set t.usedAt = :now
            where t.userId = :userId and t.purpose = :purpose and t.usedAt is null
            """)
    int invalidateOutstanding(@Param("userId") Long userId, @Param("purpose") EmailTokenPurpose purpose,
            @Param("now") Instant now);

    long countByUserIdAndPurposeAndCreatedAtAfter(Long userId, EmailTokenPurpose purpose, Instant after);

    Optional<EmailToken> findFirstByUserIdAndPurposeOrderByCreatedAtDesc(Long userId, EmailTokenPurpose purpose);

    @Modifying
    @Query("""
            delete from EmailToken t
            where t.expiresAt < :cutoff or (t.usedAt is not null and t.usedAt < :cutoff)
            """)
    int deleteStale(@Param("cutoff") Instant cutoff);
}
