package com.example.payment_service.idempotency;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class IdempotencyKeyStore {
    private final JdbcTemplate jdbcTemplate;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deleteExpiredKey(UUID key, String userId, String endpoint) {
        jdbcTemplate.update("""
                DELETE FROM idempotency_keys
                WHERE idempotency_key = ? AND user_id = ? AND endpoint = ?
                  AND expires_at <= CURRENT_TIMESTAMP
                """, key, userId, endpoint);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insert(UUID key, String userId, String endpoint, String requestHash) {
        jdbcTemplate.update("""
                INSERT INTO idempotency_keys
                    (idempotency_key, user_id, endpoint, request_hash, status, created_at, expires_at)
                VALUES (?, ?, ?, ?, 'IN_PROGRESS', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP + INTERVAL '24 hours')
                """, key, userId, endpoint, requestHash);
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public StoredIdempotencyRecord find(UUID key, String userId, String endpoint) {
        List<StoredIdempotencyRecord> records = jdbcTemplate.query("""
                SELECT request_hash, status, response_status, response_body
                FROM idempotency_keys
                WHERE idempotency_key = ? AND user_id = ? AND endpoint = ?
                """, (result, row) -> {
            int responseStatus = result.getInt("response_status");
            Integer storedStatus = result.wasNull() ? null : responseStatus;
            return new StoredIdempotencyRecord(result.getString("request_hash"), result.getString("status"),
                    storedStatus, result.getString("response_body"));
        }, key, userId, endpoint);
        return records.stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Idempotency claim disappeared"));
    }

    @Transactional
    public void complete(UUID key, String userId, String endpoint, int responseStatus, String responseBody) {
        int updated = jdbcTemplate.update("""
                UPDATE idempotency_keys
                SET status = 'COMPLETED', response_status = ?, response_body = ?
                WHERE idempotency_key = ? AND user_id = ? AND endpoint = ? AND status = 'IN_PROGRESS'
                """, responseStatus, responseBody, key, userId, endpoint);
        if (updated != 1) {
            throw new IllegalStateException("Idempotency claim could not be completed");
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void release(UUID key, String userId, String endpoint) {
        jdbcTemplate.update("""
                DELETE FROM idempotency_keys
                WHERE idempotency_key = ? AND user_id = ? AND endpoint = ? AND status = 'IN_PROGRESS'
                """, key, userId, endpoint);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deleteExpired() {
        return jdbcTemplate.update("DELETE FROM idempotency_keys WHERE expires_at <= CURRENT_TIMESTAMP");
    }
}
