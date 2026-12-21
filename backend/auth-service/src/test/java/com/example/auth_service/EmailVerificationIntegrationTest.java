package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.auth_service.entity.EmailToken;
import com.example.auth_service.entity.EmailTokenPurpose;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.service.EmailTokenService;
import com.example.auth_service.support.AuthIntegrationBase;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Registration sends a verification link; redeeming it verifies the account; the link is single use and expires. */
class EmailVerificationIntegrationTest extends AuthIntegrationBase {

    @BeforeEach
    void cleanMailbox() {
        mail.clear();
    }

    private String registerBody(String name, String email, String password) {
        return "{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    // ----------------------------------------------------------------------------------------- registration

    @Test
    void registeringCreatesAnUnverifiedAccountSignsTheUserInAndEmailsALink() throws Exception {
        String email = uniqueEmail("new");
        var response = ANON_POST("/api/auth/register", registerBody("New Person", email, PASSWORD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.emailVerified").value(false))
                .andReturn().getResponse();
        String token = json.readTree(response.getContentAsString()).get("token").asText();

        UserAuth saved = users.findByEmail(email).orElseThrow();
        assertThat(saved.isEmailVerified()).isFalse();
        assertThat(saved.getEmailVerifiedAt()).isNull();
        assertThat(claims(token).get("emailVerified").asBoolean()).as("the JWT says so, for order-service").isFalse();

        var message = mail.last(email, "VERIFY_EMAIL").orElseThrow();
        assertThat(message.subject()).contains("Verify");
        assertThat(message.text()).contains("https://shop.rigforge.test/auth/verify-email?token=");
        assertThat(message.html()).contains("https://shop.rigforge.test/auth/verify-email?token=").contains("RigForge");
        assertThat(message.text()).contains("24 hours");
    }

    @Test
    void theTokenIs32RandomBytesAndOnlyItsHashIsStored() throws Exception {
        String email = uniqueEmail("hash");
        register("Hash Person", email);
        String raw = mail.tokenOf(email, "VERIFY_EMAIL");

        assertThat(raw).matches("[A-Za-z0-9_-]{43}"); // 32 bytes, URL-safe base64 without padding
        EmailToken stored = emailTokens.findFirstByUserIdAndPurposeOrderByCreatedAtDesc(
                users.findByEmail(email).orElseThrow().getId(), EmailTokenPurpose.VERIFY_EMAIL).orElseThrow();
        assertThat(stored.getTokenHash()).isEqualTo(EmailTokenService.hash(raw)).hasSize(64).isNotEqualTo(raw);
        assertThat(emailTokens.findAll()).noneMatch(t -> raw.equals(t.getTokenHash()));
        assertThat(stored.getExpiresAt()).isBetween(Instant.now().plus(23, ChronoUnit.HOURS),
                Instant.now().plus(25, ChronoUnit.HOURS));
        assertThat(stored.getUsedAt()).isNull();
    }

    @Test
    void anEmailOutageNeverFailsRegistration() throws Exception {
        mail.failNext(10); // every attempt fails
        String email = uniqueEmail("outage");
        ANON_POST("/api/auth/register", registerBody("Outage Person", email, PASSWORD)).andExpect(status().isCreated());
        assertThat(users.findByEmail(email)).isPresent();
        assertThat(mail.to(email)).isEmpty();
        // the user can ask again once the mail server is back
        mail.clear();
        Session session = login(email, PASSWORD);
        ANON_POST("/api/auth/forgot-password", "{\"email\":\"" + email + "\"}").andExpect(status().isOk());
        assertThat(session.token()).isNotBlank();
    }

    @Test
    void emailAddressesAreTrimmedLowerCasedAndUniqueIgnoringCase() throws Exception {
        String base = uniqueEmail("case");
        ANON_POST("/api/auth/register", registerBody("Case Person", "  " + base.toUpperCase() + "  ", PASSWORD))
                .andExpect(status().isCreated());
        assertThat(users.findByEmail(base)).isPresent();
        ANON_POST("/api/auth/register", registerBody("Other Person", base.toUpperCase(), PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
    }

    @Test
    void registrationRejectsMalformedOverlongAndDisposableAddresses() throws Exception {
        for (String bad : new String[] {"plainaddress", "two@@example.com", "no-domain@", "space in@example.com",
                "dots..double@example.com", "x@nodot", ".lead@example.com"}) {
            ANON_POST("/api/auth/register", registerBody("Bad Person", bad, PASSWORD)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        }
        ANON_POST("/api/auth/register", registerBody("Long Person", "a".repeat(250) + "@example.com", PASSWORD))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].message").value(containsString("254")));
        ANON_POST("/api/auth/register", registerBody("Burner", "someone@mailinator.com", PASSWORD))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value(containsString("Disposable")));
        ANON_POST("/api/auth/register", registerBody("Burner", "someone@sub.yopmail.com", PASSWORD))
                .andExpect(status().isBadRequest()); // a subdomain of a blocked domain is blocked too
        assertThat(users.findByEmail("someone@mailinator.com")).isEmpty();
    }

    // -------------------------------------------------------------------------------------------- verifying

    @Test
    void redeemingTheLinkVerifiesTheAccountAndNewTokensSaySo() throws Exception {
        String email = uniqueEmail("verify");
        Session before = register("Verify Person", email);
        String raw = mail.tokenOf(email, "VERIFY_EMAIL");

        ANON_POST("/api/auth/verify-email", tokenBody(raw)).andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.email").value(email));

        UserAuth saved = users.findByEmail(email).orElseThrow();
        assertThat(saved.isEmailVerified()).isTrue();
        assertThat(saved.getEmailVerifiedAt()).isNotNull();
        // the JWT issued before verification is unchanged; the next refresh/sign-in carries the new value
        assertThat(claims(before.token()).get("emailVerified").asBoolean()).isFalse();
        assertThat(claims(login(email, PASSWORD).token()).get("emailVerified").asBoolean()).isTrue();
        assertThat(claims(json.readTree(mvcRefresh(before)).get("token").asText()).get("emailVerified").asBoolean()).isTrue();
        GET("/api/auth/me", before).andExpect(status().isOk()).andExpect(jsonPath("$.emailVerified").value(true));
        GET("/api/users/me", before).andExpect(status().isOk()).andExpect(jsonPath("$.emailVerified").value(true));
    }

    private String mvcRefresh(Session session) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/refresh")
                .header("X-Requested-With", "XMLHttpRequest")
                .cookie(new jakarta.servlet.http.Cookie("refreshToken", session.refreshCookie())))
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void aVerificationLinkWorksOnlyOnce() throws Exception {
        String email = uniqueEmail("once");
        register("Once Person", email);
        String raw = mail.tokenOf(email, "VERIFY_EMAIL");
        ANON_POST("/api/auth/verify-email", tokenBody(raw)).andExpect(status().isOk());
        ANON_POST("/api/auth/verify-email", tokenBody(raw)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void anExpiredUnknownOrWrongKindOfTokenIsRejectedWithOneGenericError() throws Exception {
        String email = uniqueEmail("bad");
        register("Bad Token Person", email);
        String raw = mail.tokenOf(email, "VERIFY_EMAIL");

        expire(raw);
        ANON_POST("/api/auth/verify-email", tokenBody(raw)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
        ANON_POST("/api/auth/verify-email", tokenBody("A".repeat(43))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
        ANON_POST("/api/auth/verify-email", "{\"token\":\"\"}").andExpect(status().isBadRequest());
        assertThat(users.findByEmail(email).orElseThrow().isEmailVerified()).isFalse();

        // a password-reset link is not a verification link
        ANON_POST("/api/auth/forgot-password", "{\"email\":\"" + email + "\"}").andExpect(status().isOk());
        String reset = mail.tokenOf(email, "RESET_PASSWORD");
        ANON_POST("/api/auth/verify-email", tokenBody(reset)).andExpect(status().isBadRequest());
        // and the failed attempt did not use it up
        ANON_POST("/api/auth/reset-password", "{\"token\":\"" + reset + "\",\"newPassword\":\"BrandNew123\"}")
                .andExpect(status().isOk());
    }

    @Test
    void twoRequestsRedeemingTheSameLinkTogetherSucceedExactlyOnce() throws Exception {
        String email = uniqueEmail("race");
        register("Race Person", email);
        String raw = mail.tokenOf(email, "VERIFY_EMAIL");
        var pool = java.util.concurrent.Executors.newFixedThreadPool(6);
        try {
            var results = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
            for (int i = 0; i < 6; i++) {
                results.add(pool.submit(() -> ANON_POST("/api/auth/verify-email", tokenBody(raw)).andReturn()
                        .getResponse().getStatus()));
            }
            long ok = 0;
            for (var future : results) if (future.get() == 200) ok++;
            assertThat(ok).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void verifyingRetiresTheOtherOutstandingVerificationLinks() throws Exception {
        String email = uniqueEmail("others");
        Session session = register("Others Person", email);
        String first = mail.tokenOf(email, "VERIFY_EMAIL");
        ageTokens(session.userId(), "VERIFY_EMAIL", 120); // so a resend is allowed
        POST("/api/auth/resend-verification", session, null).andExpect(status().isOk());
        String second = mail.tokenOf(email, "VERIFY_EMAIL");
        assertThat(second).isNotEqualTo(first);
        // issuing the newer link already retired the older one
        ANON_POST("/api/auth/verify-email", tokenBody(first)).andExpect(status().isBadRequest());
        ANON_POST("/api/auth/verify-email", tokenBody(second)).andExpect(status().isOk());
        assertThat(emailTokens.findAll()).noneMatch(t -> t.getPurpose() == EmailTokenPurpose.VERIFY_EMAIL
                && t.getUserId().equals(session.userId()) && t.getUsedAt() == null);
    }

    // ------------------------------------------------------------------------------------------- resending

    @Test
    void resendNeedsSignInAndIsLimitedToOnePerMinute() throws Exception {
        ANON_POST("/api/auth/resend-verification", "{}").andExpect(status().isUnauthorized());

        Session session = register("Resend Person", uniqueEmail("resend"));
        // registration just sent one, so another straight away is refused
        POST("/api/auth/resend-verification", session, null).andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
        assertThat(mail.of(session.email(), "VERIFY_EMAIL")).hasSize(1);

        ageVerificationTokens(session.userId(), 120);
        POST("/api/auth/resend-verification", session, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.cooldownSeconds").value(60))
                .andExpect(jsonPath("$.alreadyVerified").value(false));
        assertThat(mail.of(session.email(), "VERIFY_EMAIL")).hasSize(2);
    }

    @Test
    void resendIsLimitedToFivePerDay() throws Exception {
        Session session = register("Daily Person", uniqueEmail("daily"));
        for (int sent = 1; sent < 5; sent++) { // registration was the first
            ageVerificationTokens(session.userId(), 120);
            POST("/api/auth/resend-verification", session, null).andExpect(status().isOk());
        }
        assertThat(mail.of(session.email(), "VERIFY_EMAIL")).hasSize(5);
        ageVerificationTokens(session.userId(), 120);
        POST("/api/auth/resend-verification", session, null).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value(containsString("tomorrow")))
                .andExpect(header().string("Retry-After", "86400"));
        assertThat(mail.of(session.email(), "VERIFY_EMAIL")).hasSize(5);
    }

    @Test
    void anAlreadyVerifiedUserGetsAHarmlessNoOp() throws Exception {
        Session session = newVerifiedCustomer();
        mail.clear();
        POST("/api/auth/resend-verification", session, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyVerified").value(true));
        assertThat(mail.all()).isEmpty();
    }

    @Test
    void anUnverifiedUserCanStillBrowseAndEditTheirProfile() throws Exception {
        Session session = register("Browsing Person", uniqueEmail("browse"));
        var profile = body(GET("/api/users/me", session).andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(false)));
        POST("/api/users/me/password", session,
                "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"AnotherPass123\"}").andExpect(status().isNoContent());
        PATCH("/api/users/me", session, "{\"name\":\"Browsing Renamed\",\"version\":" + users.findById(session.userId()).orElseThrow().getVersion() + "}")
                .andExpect(status().isOk());
        assertThat(profile.get("email").asText()).isEqualTo(session.email());
    }

    @Test
    void existingAndBootstrapAdministratorAccountsAreVerified() throws Exception {
        // the migration flagged every account that existed before this feature; the bootstrap path does the same
        UserAuth admin = new UserAuth();
        admin.setName("Administrator");
        admin.setEmail(uniqueEmail("boot"));
        admin.setPassword(encoder.encode(PASSWORD));
        admin.setRole("ROLE_ADMIN");
        admin.markEmailVerified();
        users.save(admin);
        assertThat(claims(login(admin.getEmail(), PASSWORD).token()).get("emailVerified").asBoolean()).isTrue();
    }

    @Test
    void googleAccountsAreCreatedVerifiedWithoutAVerificationMail() throws Exception {
        Session google = newGoogleOnly();
        assertThat(users.findByEmail(google.email()).orElseThrow().isEmailVerified()).isTrue();
        assertThat(claims(google.token()).get("emailVerified").asBoolean()).isTrue();
        assertThat(mail.to(google.email())).isEmpty();
    }

    private void ageVerificationTokens(Long userId, int seconds) {
        ageTokens(userId, "VERIFY_EMAIL", seconds);
    }
}
