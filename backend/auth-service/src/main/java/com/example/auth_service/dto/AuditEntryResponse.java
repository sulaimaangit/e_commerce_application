package com.example.auth_service.dto;

import com.example.auth_service.entity.UserAudit;
import java.time.Instant;

public record AuditEntryResponse(String action, String actorEmail, String details, Instant at) {
    public static AuditEntryResponse from(UserAudit a) {
        return new AuditEntryResponse(a.getAction(), a.getActorEmail(), a.getDetails(), a.getCreatedAt());
    }
}
