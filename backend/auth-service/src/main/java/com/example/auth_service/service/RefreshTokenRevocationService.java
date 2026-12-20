package com.example.auth_service.service;

import com.example.auth_service.entity.RefreshTokenStatus;
import com.example.auth_service.repository.RefreshTokenSessionRepo;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RefreshTokenRevocationService {

    private final RefreshTokenSessionRepo refreshTokens;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeFamily(UUID familyId) {
        refreshTokens.revokeActiveFamily(familyId, RefreshTokenStatus.ACTIVE,
                RefreshTokenStatus.REVOKED, Instant.now());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeToken(String tokenHash) {
        refreshTokens.revokeActiveToken(tokenHash, RefreshTokenStatus.ACTIVE,
                RefreshTokenStatus.REVOKED, Instant.now());
    }
}
