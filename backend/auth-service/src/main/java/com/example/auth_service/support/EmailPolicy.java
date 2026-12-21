package com.example.auth_service.support;

import com.example.auth_service.exception.ApiException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The one place that decides whether an email address is acceptable: trimmed and lower-cased, RFC-style shape, at most
 * 254 characters, and not from a disposable-mail domain (a small configurable list).
 *
 * <p>Disposable domains are only refused when an address is being <em>added</em> (registration, e-mail change). Signing
 * in or asking for a reset with one never fails because of it.
 */
@Component
public class EmailPolicy {
    public static final int MAX_LENGTH = 254;
    static final String INVALID = "Enter a valid email address";
    static final String TOO_LONG = "Email address must be at most 254 characters";
    static final String DISPOSABLE = "Please use a permanent email address. Disposable email services aren't accepted";

    // local part: dot-separated atoms of RFC 5322 "atext"; domain: dot-separated labels, last label alphabetic >= 2.
    private static final Pattern SHAPE = Pattern.compile(
            "^[a-z0-9!#$%&'*+/=?^_`{|}~-]+(\\.[a-z0-9!#$%&'*+/=?^_`{|}~-]+)*"
                    + "@([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$");

    private final Set<String> disposableDomains;

    public EmailPolicy(@Value("${app.auth.disposable-domains:mailinator.com,guerrillamail.com,10minutemail.com,"
            + "tempmail.com,temp-mail.org,yopmail.com,trashmail.com,sharklasers.com,getnada.com,throwawaymail.com,"
            + "maildrop.cc,dispostable.com,fakeinbox.com}") String disposableDomains) {
        this.disposableDomains = Arrays.stream(disposableDomains == null ? new String[0] : disposableDomains.split(","))
                .map(domain -> domain.trim().toLowerCase(Locale.ROOT))
                .filter(domain -> !domain.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Trimmed and lower-cased. Does not validate. */
    public static String normalise(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    /** Whether the (normalised) address has a plausible shape and length. */
    public static boolean wellFormed(String normalised) {
        return !normalised.isEmpty() && normalised.length() <= MAX_LENGTH && SHAPE.matcher(normalised).matches();
    }

    /** Whether the address belongs to a configured disposable domain, or a subdomain of one. */
    public boolean disposable(String normalised) {
        int at = normalised.lastIndexOf('@');
        if (at < 0) return false;
        String domain = normalised.substring(at + 1);
        return disposableDomains.stream().anyMatch(blocked -> domain.equals(blocked) || domain.endsWith("." + blocked));
    }

    /**
     * Returns the normalised address, or throws a 400 with a field error on {@code field}. Use for addresses being
     * added to the system.
     */
    public String requireAcceptable(String email, String field) {
        String normalised = normalise(email);
        if (normalised.length() > MAX_LENGTH) throw ApiException.invalid(TOO_LONG, field, TOO_LONG);
        if (!wellFormed(normalised)) throw ApiException.invalid(INVALID, field, INVALID);
        if (disposable(normalised)) throw ApiException.invalid(DISPOSABLE, field, DISPOSABLE);
        return normalised;
    }

    /** Like {@link #requireAcceptable} but lets disposable domains through (sign-in, password reset). */
    public String requireWellFormed(String email, String field) {
        String normalised = normalise(email);
        if (normalised.length() > MAX_LENGTH) throw ApiException.invalid(TOO_LONG, field, TOO_LONG);
        if (!wellFormed(normalised)) throw ApiException.invalid(INVALID, field, INVALID);
        return normalised;
    }
}
