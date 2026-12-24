package com.example.auth_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** An address an account gave up by changing its email. Still reserved for that account: see EmailOwnership. */
@Entity
@Table(name = "released_email")
@Getter
@Setter
public class ReleasedEmail {
    @Id
    @Column(length = 254)
    private String email;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "released_at", nullable = false)
    private Instant releasedAt;
}
