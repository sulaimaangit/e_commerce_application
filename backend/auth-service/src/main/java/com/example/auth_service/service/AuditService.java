package com.example.auth_service.service;

import com.example.auth_service.entity.UserAudit;
import com.example.auth_service.repository.UserAuditRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuditService {
    private final UserAuditRepo audits;

    /** Joins the caller's transaction, so the trail and the change are saved (or rolled back) together. */
    public void record(Long userId, Long actorId, String actorEmail, String action, String details) {
        UserAudit audit = new UserAudit();
        audit.setUserId(userId);
        audit.setActorId(actorId);
        audit.setActorEmail(actorEmail);
        audit.setAction(action);
        audit.setDetails(details != null && details.length() > 500 ? details.substring(0, 500) : details);
        audits.save(audit);
    }
}
