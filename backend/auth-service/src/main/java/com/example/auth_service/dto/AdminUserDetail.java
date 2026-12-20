package com.example.auth_service.dto;

import java.time.Instant;
import java.util.List;

/** What an administrator can see about a customer: profile, saved addresses and the recent audit trail. */
public record AdminUserDetail(ProfileResponse profile, String status, Instant deactivatedAt,
        List<AddressResponse> addresses, List<AuditEntryResponse> audit) {
}
