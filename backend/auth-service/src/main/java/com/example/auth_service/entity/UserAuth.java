package com.example.auth_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.Version;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "user_auth")
@Getter
@Setter
public class UserAuth {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique=true)
    private String email;

    /** BCrypt hash; null for Google-only accounts until they set a password. Never returned by any API. */
    @Column
    private String password;

    @Column(nullable = false)
    private String role = "ROLE_USER";

    @Enumerated(EnumType.STRING)
    @Column(name = "auth_provider", nullable = false, length = 10)
    private AuthProvider authProvider = AuthProvider.LOCAL;

    /** Google's stable account id ("sub"). Internal only: never returned by any API. */
    @Column(name = "google_subject", length = 64)
    private String googleSubject;

    /** Indian mobile, stored as +91XXXXXXXXXX. */
    @Column(length = 13)
    private String phone;

    @Column(name = "avatar_url", length = 1000)
    private String avatarUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AccountStatus status = AccountStatus.ACTIVE;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    /**
     * Whether the owner has proved they control {@link #email}. Unverified accounts can browse, fill a cart and edit
     * their profile, but cannot place orders. Accounts that existed before verification was introduced are verified.
     */
    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified = false;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    /** Optimistic lock: concurrent edits of the same account fail instead of overwriting each other. */
    @Version
    private Long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    /** Marks the address as proven (idempotent). */
    public void markEmailVerified() {
        if (!emailVerified) {
            emailVerified = true;
            emailVerifiedAt = Instant.now();
        }
    }

    public boolean hasPassword() {
        return password != null && !password.isBlank();
    }

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

}
