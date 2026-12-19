package com.example.payment_service.idempotency;

import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class IdempotencyCoordinator {
    private final IdempotencyKeyStore store;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public IdempotencyClaim claim(UUID key, String userId, String endpoint, Object request) {
        String requestHash = hash(request);
        store.deleteExpiredKey(key, userId, endpoint);
        try {
            store.insert(key, userId, endpoint, requestHash);
            return new IdempotencyClaim(null, null);
        } catch (DuplicateKeyException duplicate) {
            StoredIdempotencyRecord existing = store.find(key, userId, endpoint);
            if (!requestHash.equals(existing.requestHash())) {
                throw new IdempotencyKeyReusedException();
            }
            if ("COMPLETED".equals(existing.status())) {
                return new IdempotencyClaim(existing.responseStatus(), existing.responseBody());
            }
            throw new IdempotencyInProgressException();
        }
    }

    public void complete(UUID key, String userId, String endpoint, int responseStatus, String responseBody) {
        store.complete(key, userId, endpoint, responseStatus, responseBody);
    }

    public void release(UUID key, String userId, String endpoint) {
        store.release(key, userId, endpoint);
    }

    private String hash(Object request) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(objectMapper.writeValueAsBytes(request)));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not hash idempotent request", exception);
        }
    }
}
