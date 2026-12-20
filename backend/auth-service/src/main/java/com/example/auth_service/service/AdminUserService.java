package com.example.auth_service.service;

import com.example.auth_service.dto.AddressResponse;
import com.example.auth_service.dto.AdminUserDetail;
import com.example.auth_service.dto.AdminUserPage;
import com.example.auth_service.dto.AdminUserSummary;
import com.example.auth_service.dto.AdminUserUpdateRequest;
import com.example.auth_service.dto.AuditEntryResponse;
import com.example.auth_service.dto.ProfileResponse;
import com.example.auth_service.entity.AccountStatus;
import com.example.auth_service.entity.AuthProvider;
import com.example.auth_service.entity.RefreshTokenStatus;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.exception.ApiErrorResponse.FieldError;
import com.example.auth_service.exception.ApiException;
import com.example.auth_service.repository.AuthRepo;
import com.example.auth_service.repository.RefreshTokenSessionRepo;
import com.example.auth_service.repository.UserAddressRepo;
import com.example.auth_service.repository.UserAuditRepo;
import com.example.auth_service.support.PhoneNumbers;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrator tools for customer accounts. Admins can correct a name or phone and switch an account on or off;
 * they cannot change roles, emails or passwords. Every change is audited with who made it.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class AdminUserService {
    private final AuthRepo users;
    private final UserAddressRepo addresses;
    private final UserAuditRepo audits;
    private final RefreshTokenSessionRepo sessions;
    private final AuditService audit;
    private final AccountService accounts;

    @Transactional(readOnly = true)
    public AdminUserPage search(String q, String role, String status, String provider, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.invalid("Page must be non-negative and size between 1 and 100", "size", "Must be between 1 and 100");
        }
        Specification<UserAuth> spec = (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String text = q.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
                String like = "%" + text + "%";
                List<Predicate> any = new ArrayList<>();
                any.add(cb.like(cb.lower(root.get("name")), like, '\\'));
                any.add(cb.like(cb.lower(root.get("email")), like, '\\'));
                String digits = q.replaceAll("[^0-9]", "");
                if (digits.length() >= 3) any.add(cb.like(cb.coalesce(root.<String>get("phone"), ""), "%" + digits + "%"));
                all.add(cb.or(any.toArray(Predicate[]::new)));
            }
            if (role != null && !role.isBlank()) {
                String normalised = role.trim().toUpperCase(Locale.ROOT);
                all.add(cb.equal(root.get("role"), normalised.startsWith("ROLE_") ? normalised : "ROLE_" + normalised));
            }
            if (status != null && !status.isBlank()) all.add(cb.equal(root.get("status"), parse(AccountStatus.class, status, "status")));
            if (provider != null && !provider.isBlank()) all.add(cb.equal(root.get("authProvider"), parse(AuthProvider.class, provider, "provider")));
            return cb.and(all.toArray(Predicate[]::new));
        };
        Page<UserAuth> found = users.findAll(spec, PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new AdminUserPage(found.getContent().stream().map(AdminUserSummary::from).toList(), found.getNumber(),
                found.getSize(), found.getTotalElements(), found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AdminUserDetail detail(Long id) {
        UserAuth user = users.findById(id).orElseThrow(() -> ApiException.notFound("User not found"));
        return toDetail(user);
    }

    public AdminUserDetail update(Long id, AdminUserUpdateRequest request, Long actorId) {
        UserAuth actor = accounts.requireActive(actorId);
        UserAuth user = users.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("User not found"));
        if (request.version() != null && !request.version().equals(user.getVersion())) {
            throw ApiException.conflict("This account was changed elsewhere. Reload it and try again.");
        }
        List<FieldError> problems = new ArrayList<>();
        String name = request.name().trim();
        if (name.length() < 2) problems.add(new FieldError("name", "Name must be 2 to 100 characters"));
        String phone = null;
        if (request.phone() != null && !request.phone().isBlank()) {
            phone = PhoneNumbers.normalise(request.phone()).orElse(null);
            if (phone == null) problems.add(new FieldError("phone", "Enter a 10-digit Indian mobile number starting with 6, 7, 8 or 9"));
        }
        if (!problems.isEmpty()) throw ApiException.invalid("Validation failed", problems);
        List<String> changed = new ArrayList<>();
        if (!name.equals(user.getName())) changed.add("name");
        if (!Objects.equals(phone, user.getPhone())) changed.add("phone");
        user.setName(name);
        user.setPhone(phone);
        users.saveAndFlush(user);
        if (!changed.isEmpty()) audit.record(id, actor.getId(), actor.getEmail(), "ADMIN_PROFILE_UPDATED", "Changed: " + String.join(", ", changed));
        return toDetail(user);
    }

    public AdminUserSummary deactivate(Long id, Long actorId) {
        UserAuth actor = accounts.requireActive(actorId);
        if (actor.getId().equals(id)) throw ApiException.forbidden("You can't deactivate your own account here");
        UserAuth user = users.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("User not found"));
        if (user.isActive()) {
            if ("ROLE_ADMIN".equals(user.getRole()) && users.countByRoleAndStatus("ROLE_ADMIN", AccountStatus.ACTIVE) <= 1) {
                throw ApiException.conflict("This is the last active administrator and can't be deactivated");
            }
            user.setStatus(AccountStatus.DEACTIVATED);
            user.setDeactivatedAt(Instant.now());
            users.saveAndFlush(user);
            sessions.revokeAllActiveForUser(id, RefreshTokenStatus.ACTIVE, RefreshTokenStatus.REVOKED, Instant.now());
            audit.record(id, actor.getId(), actor.getEmail(), "ADMIN_DEACTIVATED", null);
        }
        return AdminUserSummary.from(user);
    }

    public AdminUserSummary activate(Long id, Long actorId) {
        UserAuth actor = accounts.requireActive(actorId);
        UserAuth user = users.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("User not found"));
        if (!user.isActive()) {
            user.setStatus(AccountStatus.ACTIVE);
            user.setDeactivatedAt(null);
            users.saveAndFlush(user);
            audit.record(id, actor.getId(), actor.getEmail(), "ADMIN_ACTIVATED", null);
        }
        return AdminUserSummary.from(user);
    }

    private AdminUserDetail toDetail(UserAuth user) {
        List<AddressResponse> saved = addresses.findByUserIdOrderByDefaultAddressDescCreatedAtDescIdDesc(user.getId())
                .stream().map(AddressResponse::from).toList();
        List<AuditEntryResponse> trail = audits.findByUserIdOrderByCreatedAtDescIdDesc(user.getId(), PageRequest.of(0, 20))
                .stream().map(AuditEntryResponse::from).toList();
        return new AdminUserDetail(ProfileResponse.from(user), user.getStatus().name(), user.getDeactivatedAt(), saved, trail);
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value, String field) {
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw ApiException.invalid("Unknown " + field + " '" + value + "'", field, "Not a valid " + field);
        }
    }
}
