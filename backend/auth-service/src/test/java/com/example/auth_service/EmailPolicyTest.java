package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.auth_service.exception.ApiException;
import com.example.auth_service.support.EmailPolicy;
import org.junit.jupiter.api.Test;

class EmailPolicyTest {
    private final EmailPolicy policy = new EmailPolicy("mailinator.com, Yopmail.com ,");

    @Test
    void normalisesCaseAndSpaces() {
        assertThat(EmailPolicy.normalise("  Asha.Rao@Example.COM ")).isEqualTo("asha.rao@example.com");
        assertThat(policy.requireAcceptable("  Asha.Rao@Example.COM ", "email")).isEqualTo("asha.rao@example.com");
        assertThat(EmailPolicy.normalise(null)).isEmpty();
    }

    @Test
    void acceptsOrdinaryAddressesIncludingPlusTagsAndSubdomains() {
        for (String ok : new String[] {"a@b.co", "first.last@example.com", "name+tag@example.co.in", "x_y-z@mail.example.org",
                "o'brien@example.ie", "12345@example.com"}) {
            assertThat(EmailPolicy.wellFormed(ok)).as(ok).isTrue();
        }
    }

    @Test
    void rejectsMalformedAddresses() {
        for (String bad : new String[] {"", "plain", "@example.com", "a@", "a@@b.com", "a b@example.com", "a@b",
                "a@b.c", "a..b@example.com", ".a@example.com", "a.@example.com", "a@-bad.com", "a@bad-.com",
                "a@exam_ple.com", "a@example.123", "a@example..com", "<a>@example.com"}) {
            assertThat(EmailPolicy.wellFormed(EmailPolicy.normalise(bad))).as(bad).isFalse();
        }
    }

    @Test
    void enforcesTheRfcLengthOfTwoHundredFiftyFour() {
        String local = "a".repeat(64);
        String atLimit = local + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(53) + ".com";
        assertThat(atLimit.length()).isLessThanOrEqualTo(254);
        assertThat(EmailPolicy.wellFormed(atLimit)).isTrue();
        String tooLong = "a".repeat(250) + "@example.com";
        assertThat(tooLong.length()).isGreaterThan(254);
        assertThatThrownBy(() -> policy.requireAcceptable(tooLong, "email"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status().value()).isEqualTo(400);
                    assertThat(e.fieldErrors().get(0).field()).isEqualTo("email");
                    assertThat(e.fieldErrors().get(0).message()).contains("254");
                });
    }

    @Test
    void refusesConfiguredDisposableDomainsAndTheirSubdomainsButNotLookalikes() {
        assertThat(policy.disposable("x@mailinator.com")).isTrue();
        assertThat(policy.disposable("x@YOPMAIL.com".toLowerCase())).isTrue();
        assertThat(policy.disposable("x@inbox.mailinator.com")).isTrue();
        assertThat(policy.disposable("x@notmailinator.com")).isFalse();
        assertThat(policy.disposable("x@mailinator.com.example.org")).isFalse();
        assertThatThrownBy(() -> policy.requireAcceptable("x@mailinator.com", "email"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getMessage()).contains("Disposable"));
        // signing in or resetting a password is never blocked because of the domain
        assertThat(policy.requireWellFormed("X@Mailinator.com", "email")).isEqualTo("x@mailinator.com");
    }

    @Test
    void theDisposableListIsConfigurableAndCanBeEmpty() {
        EmailPolicy none = new EmailPolicy("");
        assertThat(none.disposable("x@mailinator.com")).isFalse();
        EmailPolicy custom = new EmailPolicy("burner.example");
        assertThat(custom.disposable("x@burner.example")).isTrue();
        assertThat(custom.disposable("x@mailinator.com")).isFalse();
    }
}
