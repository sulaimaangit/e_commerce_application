package com.example.auth_service.service;

import com.example.auth_service.entity.ReleasedEmail;
import com.example.auth_service.repository.AuthRepo;
import com.example.auth_service.repository.ReleasedEmailRepo;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Which account an email address belongs to, now or in the past. Orders, carts and payments are keyed by email, so an
 * address that has ever been one account's must never become another's: its new holder would inherit the order
 * history, with the name, phone number and home address in it.
 */
@Service
@RequiredArgsConstructor
public class EmailOwnership {
    private final AuthRepo users;
    private final ReleasedEmailRepo released;

    /** Whether the account ({@code null} for one being created) may start using this normalised address. */
    @Transactional(readOnly = true)
    public boolean available(String email, Long userId) {
        // In this order: an address leaves user_auth and enters released_email in one transaction, so once the first
        // query no longer finds it the second one does.
        if (users.existsByEmailIgnoreCase(email)) return false;
        return released.findById(email).map(former -> former.getUserId().equals(userId)).orElse(true);
    }

    /** Records that the account moved from one address to another, in the caller's transaction. */
    @Transactional
    public void moved(Long userId, String from, String to) {
        released.findById(to).ifPresent(released::delete); // going back to an address it had before
        ReleasedEmail former = new ReleasedEmail();
        former.setEmail(from);
        former.setUserId(userId);
        former.setReleasedAt(Instant.now());
        released.save(former);
    }
}
