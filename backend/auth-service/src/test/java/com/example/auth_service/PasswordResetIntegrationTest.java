package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.auth_service.entity.EmailTokenPurpose;
import com.example.auth_service.service.EmailTokenService;
import com.example.auth_service.support.AuthIntegrationBase;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PasswordResetIntegrationTest extends AuthIntegrationBase {
    private static final String NEW_PASSWORD = "BrandNewPass1";

    @BeforeEach
    void cleanMailbox() {
        mail.clear();
    }

    private String forgot(String email) {
        return "{\"email\":\"" + email + "\"}";
    }

    private String reset(String token, String password) {
        return "{\"token\":\"" + token + "\",\"newPassword\":\"" + password + "\"}";
    }

    private int loginStatus(String email, String password) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login")
                .contentType("application/json")
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")).andReturn().getResponse().getStatus();
    }

    // ------------------------------------------------------------------------------------- no enumeration

    @Test
    void forgotPasswordAnswersIdenticallyWhetherOrNotTheAddressHasAnAccount() throws Exception {
        Session known = newCustomer();
        String unknown = uniqueEmail("nobody");

        String forKnown = ANON_POST("/api/auth/forgot-password", forgot(known.email())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String forUnknown = ANON_POST("/api/auth/forgot-password", forgot(unknown)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(forUnknown).isEqualTo(forKnown); // byte for byte the same body
        assertThat(forKnown).contains("If an account exists");
        assertThat(mail.of(known.email(), "RESET_PASSWORD")).hasSize(1);
        assertThat(mail.to(unknown)).isEmpty();
        // case and spaces make no difference
        ANON_POST("/api/auth/forgot-password", forgot("  " + known.email().toUpperCase() + " ")).andExpect(status().isOk());
        assertThat(mail.of(known.email(), "RESET_PASSWORD")).hasSize(2);
    }

    @Test
    void deactivatedAccountsAreTreatedLikeUnknownOnes() throws Exception {
        Session user = newCustomer();
        deactivateDirectly(user.email());
        mail.clear(); // the welcome/verification mail from registration is not what is being tested
        ANON_POST("/api/auth/forgot-password", forgot(user.email())).andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("If an account exists")));
        assertThat(mail.to(user.email())).isEmpty();
    }

    @Test
    void aMalformedAddressIsRejectedButTellsNothingAboutAccounts() throws Exception {
        ANON_POST("/api/auth/forgot-password", forgot("not-an-email")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        ANON_POST("/api/auth/forgot-password", "{}").andExpect(status().isBadRequest());
        assertThat(mail.all()).isEmpty();
    }

    @Test
    void anAccountThatSignsInWithGoogleCanAlsoSetAPasswordThroughAReset() throws Exception {
        Session google = newGoogleOnly();
        ANON_POST("/api/auth/forgot-password", forgot(google.email())).andExpect(status().isOk());
        ANON_POST("/api/auth/reset-password", reset(mail.tokenOf(google.email(), "RESET_PASSWORD"), NEW_PASSWORD))
                .andExpect(status().isOk());
        assertThat(loginStatus(google.email(), NEW_PASSWORD)).isEqualTo(200);
    }

    @Test
    void thePerAccountLimitStopsMailingButStillAnswersTheSame() throws Exception {
        Session user = newCustomer();
        for (int i = 0; i < 5; i++) {
            ANON_POST("/api/auth/forgot-password", forgot(user.email())).andExpect(status().isOk());
        }
        assertThat(mail.of(user.email(), "RESET_PASSWORD")).hasSize(3); // 3 an hour, the rest are silently dropped
    }

    // -------------------------------------------------------------------------------------------- the link

    @Test
    void theResetLinkIs32RandomBytesValidFor30MinutesAndOnlyItsHashIsStored() throws Exception {
        Session user = newCustomer();
        ANON_POST("/api/auth/forgot-password", forgot(user.email())).andExpect(status().isOk());
        String raw = mail.tokenOf(user.email(), "RESET_PASSWORD");
        assertThat(raw).matches("[A-Za-z0-9_-]{43}");
        assertThat(mail.last(user.email(), "RESET_PASSWORD").orElseThrow().text())
                .contains("https://shop.rigforge.test/auth/reset-password?token=").contains("30 minutes");

        var stored = emailTokens.findByTokenHash(EmailTokenService.hash(raw)).orElseThrow();
        assertThat(stored.getPurpose()).isEqualTo(EmailTokenPurpose.RESET_PASSWORD);
        assertThat(stored.getExpiresAt()).isBetween(Instant.now().plus(Duration.ofMinutes(29)),
                Instant.now().plus(Duration.ofMinutes(31)));
        assertThat(emailTokens.findAll()).noneMatch(t -> raw.equals(t.getTokenHash()));
    }

    @Test
    void resettingChangesThePasswordEndsEverySessionAndSendsANotice() throws Exception {
        Session phone = newCustomer();
        Session laptop = login(phone.email(), PASSWORD);
        assertThat(refreshStatus(phone)).isEqualTo(200);
        phone = login(phone.email(), PASSWORD);
        ANON_POST("/api/auth/forgot-password", forgot(phone.email())).andExpect(status().isOk());
        String raw = mail.tokenOf(phone.email(), "RESET_PASSWORD");
        mail.clear();

        ANON_POST("/api/auth/reset-password", reset(raw, NEW_PASSWORD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("Sign in")));

        assertThat(loginStatus(phone.email(), PASSWORD)).isEqualTo(401);
        assertThat(loginStatus(phone.email(), NEW_PASSWORD)).isEqualTo(200);
        // ALL refresh-token families were revoked, including sessions that existed before the reset
        assertThat(refreshStatus(phone)).isEqualTo(401);
        assertThat(refreshStatus(laptop)).isEqualTo(401);
        // the "password changed" notice
        var notice = mail.last(phone.email(), "PASSWORD_CHANGED").orElseThrow();
        assertThat(notice.subject()).contains("password was changed");
        assertThat(notice.text()).doesNotContain("token=");
        // using the link proves the inbox, so the address counts as verified
        assertThat(users.findByEmail(phone.email()).orElseThrow().isEmailVerified()).isTrue();
    }

    @Test
    void aResetLinkWorksOnceAndOnlyTheNewestLinkWorks() throws Exception {
        Session user = newCustomer();
        ANON_POST("/api/auth/forgot-password", forgot(user.email())).andExpect(status().isOk());
        String older = mail.tokenOf(user.email(), "RESET_PASSWORD");
        ANON_POST("/api/auth/forgot-password", forgot(user.email())).andExpect(status().isOk());
        String newer = mail.tokenOf(user.email(), "RESET_PASSWORD");
        assertThat(newer).isNotEqualTo(older);

        ANON_POST("/api/auth/reset-password", reset(older, NEW_PASSWORD)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
        ANON_POST("/api/auth/reset-password", reset(newer, NEW_PASSWORD)).andExpect(status().isOk());
        ANON_POST("/api/auth/reset-password", reset(newer, "AnotherNewPass2")).andExpect(status().isBadRequest());
        assertThat(loginStatus(user.email(), NEW_PASSWORD)).isEqualTo(200);
        assertThat(loginStatus(user.email(), "AnotherNewPass2")).isEqualTo(401);
    }

    @Test
    void anExpiredOrUnknownOrWrongKindOfLinkChangesNothing() throws Exception {
        Session user = newCustomer();
        ANON_POST("/api/auth/forgot-password", forgot(user.email())).andExpect(status().isOk());
        String raw = mail.tokenOf(user.email(), "RESET_PASSWORD");
        expire(raw);
        ANON_POST("/api/auth/reset-password", reset(raw, NEW_PASSWORD)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
        ANON_POST("/api/auth/reset-password", reset("B".repeat(43), NEW_PASSWORD)).andExpect(status().isBadRequest());
        // a verification link cannot reset a password
        String verifyLink = mail.tokenOf(user.email(), "VERIFY_EMAIL");
        ANON_POST("/api/auth/reset-password", reset(verifyLink, NEW_PASSWORD)).andExpect(status().isBadRequest());
        assertThat(loginStatus(user.email(), PASSWORD)).isEqualTo(200);
    }

    @Test
    void aWeakPasswordIsRejectedWithoutUsingUpTheLink() throws Exception {
        Session user = newCustomer();
        ANON_POST("/api/auth/forgot-password", forgot(user.email())).andExpect(status().isOk());
        String raw = mail.tokenOf(user.email(), "RESET_PASSWORD");
        for (String weak : new String[] {"short1", "nodigitsatall", "12345678", "x".repeat(73) + "1"}) {
            ANON_POST("/api/auth/reset-password", reset(raw, weak)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("newPassword"));
        }
        ANON_POST("/api/auth/reset-password", reset(raw, NEW_PASSWORD)).andExpect(status().isOk());
    }

    @Test
    void aLinkForAnAccountDeactivatedMeanwhileDoesNotWork() throws Exception {
        Session user = newCustomer();
        ANON_POST("/api/auth/forgot-password", forgot(user.email())).andExpect(status().isOk());
        String raw = mail.tokenOf(user.email(), "RESET_PASSWORD");
        deactivateDirectly(user.email());
        ANON_POST("/api/auth/reset-password", reset(raw, NEW_PASSWORD)).andExpect(status().isBadRequest());
    }

    @Test
    void theNightlyCleanupRemovesOnlyOldExpiredOrUsedTokens() throws Exception {
        Session user = newCustomer();
        var old = tokenAt(user.userId(), Instant.now().minus(Duration.ofDays(9)), null);       // expired 9 days ago
        var usedLongAgo = tokenAt(user.userId(), Instant.now().plus(Duration.ofDays(1)), Instant.now().minus(Duration.ofDays(8)));
        var usedJustNow = tokenAt(user.userId(), Instant.now().plus(Duration.ofDays(1)), Instant.now().minusSeconds(5));
        var live = tokenAt(user.userId(), Instant.now().plus(Duration.ofHours(1)), null);
        var expiredYesterday = tokenAt(user.userId(), Instant.now().minus(Duration.ofDays(1)), null);

        int removed = emailTokenService.purge(Duration.ofDays(7));

        assertThat(removed).isGreaterThanOrEqualTo(2);
        assertThat(emailTokens.findById(old.getId())).isEmpty();
        assertThat(emailTokens.findById(usedLongAgo.getId())).isEmpty();
        assertThat(emailTokens.findById(usedJustNow.getId())).isPresent();
        assertThat(emailTokens.findById(live.getId())).isPresent();
        assertThat(emailTokens.findById(expiredYesterday.getId())).isPresent();
    }

    @org.springframework.beans.factory.annotation.Autowired
    EmailTokenService emailTokenService;

    private com.example.auth_service.entity.EmailToken tokenAt(Long userId, Instant expiresAt, Instant usedAt) {
        var token = new com.example.auth_service.entity.EmailToken();
        token.setUserId(userId);
        token.setPurpose(EmailTokenPurpose.RESET_PASSWORD);
        token.setTokenHash(EmailTokenService.hash(EmailTokenService.newRawToken()));
        token.setExpiresAt(expiresAt);
        token.setUsedAt(usedAt);
        return emailTokens.save(token);
    }
}
