package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.service.RefreshTokenCleanup;
import com.example.auth_service.support.AuthIntegrationBase;
import com.example.auth_service.support.GoogleTestTokens;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/** Ways into somebody else's account or data, each of which must stay closed. */
class AccountTakeoverIntegrationTest extends AuthIntegrationBase {
    @Autowired RefreshTokenCleanup cleanup;

    @BeforeEach
    void cleanMailbox() {
        mail.clear();
    }

    private static String registration(String name, String email, String password) {
        return "{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private static String emailChange(String newEmail) {
        return "{\"newEmail\":\"" + newEmail + "\",\"currentPassword\":\"" + PASSWORD + "\"}";
    }

    private int loginStatus(String email, String password, String clientIp) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType("application/json").header("X-Client-Ip", clientIp)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")).andReturn().getResponse().getStatus();
    }

    private ResultActions google(String email) throws Exception {
        return ANON_POST("/api/auth/google", "{\"idToken\":\""
                + GoogleTestTokens.token().email(email).subject("sub-" + email).name("Real Owner").build() + "\"}");
    }

    private void moveTo(Session who, String newEmail) throws Exception {
        POST("/api/users/me/email", who, emailChange(newEmail)).andExpect(status().isAccepted());
        ANON_POST("/api/auth/confirm-email-change", tokenBody(mail.tokenOf(newEmail, "CONFIRM_NEW_EMAIL"))).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- addresses other services key their data by

    @Test
    void anAddressSomeoneMovedAwayFromCannotBeTakenByAnyoneElse() throws Exception {
        Session owner = newCustomer();
        String old = owner.email();
        String current = uniqueEmail("moved");
        moveTo(owner, current);

        // orders placed under the old address are still found by it
        ANON_POST("/api/auth/register", registration("Stranger", old.toUpperCase(), PASSWORD)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Email is already registered"));
        google(old).andExpect(status().isConflict());
        Session stranger = newCustomer();
        POST("/api/users/me/email", stranger, emailChange(old)).andExpect(status().isConflict());
        assertThat(users.findByEmail(old)).isEmpty();

        // the person who had it can go back, which then reserves the other one
        moveTo(login(current, PASSWORD), old);
        assertThat(users.findById(owner.userId()).orElseThrow().getEmail()).isEqualTo(old);
        ANON_POST("/api/auth/register", registration("Stranger", current, PASSWORD)).andExpect(status().isConflict());
    }

    // ------------------------------------------------------------------ an intruder who already got in once

    @Test
    void resettingThePasswordStopsAnEmailChangeTheIntruderStarted() throws Exception {
        Session account = newCustomer();
        String intruders = uniqueEmail("intruder");
        POST("/api/users/me/email", account, emailChange(intruders)).andExpect(status().isAccepted());

        ANON_POST("/api/auth/forgot-password", "{\"email\":\"" + account.email() + "\"}").andExpect(status().isOk());
        ANON_POST("/api/auth/reset-password", "{\"token\":\"" + mail.tokenOf(account.email(), "RESET_PASSWORD")
                + "\",\"newPassword\":\"OwnersNewPass7\"}").andExpect(status().is2xxSuccessful());

        ANON_POST("/api/auth/confirm-email-change", tokenBody(mail.tokenOf(intruders, "CONFIRM_NEW_EMAIL")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
        assertThat(users.findById(account.userId()).orElseThrow().getEmail()).isEqualTo(account.email());
    }

    @Test
    void changingThePasswordStopsItToo() throws Exception {
        Session account = newCustomer();
        String intruders = uniqueEmail("intruder");
        POST("/api/users/me/email", account, emailChange(intruders)).andExpect(status().isAccepted());
        POST("/api/users/me/password", account, "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"OwnersNewPass7\"}")
                .andExpect(status().isNoContent());
        ANON_POST("/api/auth/confirm-email-change", tokenBody(mail.tokenOf(intruders, "CONFIRM_NEW_EMAIL")))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------- an account registered for someone else's inbox

    @Test
    void whenGoogleProvesTheRealOwnerAnUnverifiedAccountKeepsNothingOfItsCreator() throws Exception {
        String email = uniqueEmail("victim");
        Session squatter = register("Squatter", email);
        POST("/api/users/me/addresses", squatter, """
                {"label":"Home","recipientName":"Squatter","phone":"98765 43210","line1":"1 Drop Point",
                 "city":"Bengaluru","state":"karnataka","pincode":"560038"}""").andExpect(status().isCreated());

        google(email).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(squatter.userId()))
                .andExpect(jsonPath("$.name").value("Real Owner")).andExpect(jsonPath("$.emailVerified").value(true));

        assertThat(loginStatus(email, PASSWORD, "198.51.100.1")).as("the squatter's password").isEqualTo(401);
        assertThat(refreshStatus(squatter)).as("the squatter's session").isEqualTo(401);
        assertThat(users.findByEmail(email).orElseThrow().getPassword()).isNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_address WHERE user_id = ?", Long.class, squatter.userId())).isZero();
        // signing in again is an ordinary Google sign-in to the same account
        google(email).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(squatter.userId()));
    }

    // --------------------------------------------------------------------------------------- password guessing

    @Test
    void guessingIsStoppedPerClientWithoutLockingTheOwnerOut() throws Exception {
        Session owner = newCustomer();
        for (int attempt = 1; attempt <= 10; attempt++) {
            assertThat(loginStatus(owner.email(), "WrongPass" + attempt, "203.0.113.7")).as("attempt " + attempt).isEqualTo(401);
        }
        mvc.perform(post("/api/auth/login").contentType("application/json").header("X-Client-Ip", "203.0.113.7")
                .content("{\"email\":\"" + owner.email() + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.message").value(containsString("Too many attempts")));
        assertThat(loginStatus(owner.email(), PASSWORD, "198.51.100.2")).as("the owner, elsewhere").isEqualTo(200);
    }

    @Test
    void anAddressWithoutAnAccountIsLimitedJustTheSame() throws Exception {
        String nobody = uniqueEmail("nobody");
        for (int attempt = 1; attempt <= 10; attempt++) {
            assertThat(loginStatus(nobody, "WrongPass" + attempt, "203.0.113.8")).isEqualTo(401);
        }
        assertThat(loginStatus(nobody, "WrongPass11", "203.0.113.8")).isEqualTo(429);
    }

    @Test
    void aStolenAccessTokenCannotBeUsedToGuessThePassword() throws Exception {
        Session account = newCustomer();
        for (int attempt = 1; attempt <= 10; attempt++) {
            DELETE("/api/users/me", account, "{\"password\":\"WrongPass" + attempt + "\"}").andExpect(status().isBadRequest());
        }
        DELETE("/api/users/me", account, "{\"password\":\"" + PASSWORD + "\"}").andExpect(status().isTooManyRequests());
        POST("/api/users/me/password", account, "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"Another9pass\"}")
                .andExpect(status().isTooManyRequests());
        assertThat(users.findById(account.userId()).orElseThrow().isActive()).isTrue();
    }

    // -------------------------------------------------------------------------------------------- registration

    @Test
    void registrationAppliesThePasswordPolicy() throws Exception {
        for (String weak : new String[] {"alllettersonly", "123456789012", "Password123", "qwerty123", "a1" + "x".repeat(71)}) {
            String email = uniqueEmail("weak");
            ANON_POST("/api/auth/register", registration("Weak Person", email, weak)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
            assertThat(users.findByEmail(email)).as(weak).isEmpty();
        }
    }

    @Test
    void registrationRefusesNamesWithMarkupOrLineBreaksAndOverlongOnes() throws Exception {
        for (String name : new String[] {"<b>Win</b>", "Asha\\r\\nBcc: x@y.z", "N".repeat(101)}) {
            String email = uniqueEmail("name");
            ANON_POST("/api/auth/register", registration(name, email, PASSWORD)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
            assertThat(users.findByEmail(email)).isEmpty();
        }
    }

    // ------------------------------------------------------------------------------------------- forged tokens

    @Test
    void forgedAdministratorTokensAreRefused() throws Exception {
        String published = "VGhpcy1pcy1hLWZha2UtZXhhbXBsZS1rZXktZG8tbm90LXVzZS1pbi1wcm9kdWN0aW9uISE=";
        String signedWithTheExampleKey = Jwts.builder().subject("admin@example.com").claim("role", "ROLE_ADMIN")
                .claim("userId", 1).claim("tokenType", "access").issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(Base64.getDecoder().decode(published)), Jwts.SIG.HS384).compact();
        String unsigned = Jwts.builder().subject("admin@example.com").claim("role", "ROLE_ADMIN").claim("userId", 1)
                .claim("tokenType", "access").expiration(Date.from(Instant.now().plusSeconds(600))).compact();
        for (String token : new String[] {signedWithTheExampleKey, unsigned}) {
            mvc.perform(get("/api/users").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        }
        // a real customer's token with its role edited no longer matches its signature
        String[] parts = newCustomer().token().split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1])).replace("ROLE_USER", "ROLE_ADMIN");
        String edited = parts[0] + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes()) + "." + parts[2];
        mvc.perform(get("/api/users").header("Authorization", "Bearer " + edited)).andExpect(status().isUnauthorized());
    }

    /**
     * jjwt has a known weakness (CVE-2026-142242, no fixed release yet) in decompressing encrypted tokens. We never
     * configure a decryption key, so such a token has to be turned away before it is decrypted, let alone unpacked.
     */
    @Test
    void anEncryptedCompressedTokenIsTurnedAwayWithoutBeingUnpacked() throws Exception {
        String bomb = Jwts.builder().subject("a@example.com").claim("filler", "0".repeat(20_000_000))
                .compressWith(Jwts.ZIP.DEF).encryptWith(Jwts.ENC.A256GCM.key().build(), Jwts.ENC.A256GCM).compact();
        assertThat(bomb.length()).as("20 MB packed small").isLessThan(100_000);
        var threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long before = threads.getCurrentThreadAllocatedBytes();
        assertThat(refreshStatus(new Session(1L, "a@example.com", "", bomb))).isEqualTo(401);
        assertThat(threads.getCurrentThreadAllocatedBytes() - before).as("bytes allocated").isLessThan(10_000_000);
    }

    // ------------------------------------------------------------------------------------------- SQL injection

    @Test
    void sqlInTheInputIsOnlyEverData() throws Exception {
        long before = users.count();
        for (String attack : new String[] {"' OR '1'='1", "admin@example.com' --", "x'; DROP TABLE user_auth; --",
                "' UNION SELECT password FROM user_auth --"}) {
            ANON_POST("/api/auth/login", "{\"email\":\"" + attack + "\",\"password\":\"' OR '1'='1\"}")
                    .andExpect(status().is4xxClientError());
            ANON_POST("/api/auth/register", registration("Mallory", attack, PASSWORD)).andExpect(status().isBadRequest());
        }
        Session admin = newAdmin();
        for (String attack : new String[] {"' OR 1=1 --", "%' OR '1'='1", "'; DELETE FROM user_auth; --"}) {
            mvc.perform(get("/api/users").param("q", attack).header("Authorization", "Bearer " + admin.token()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        }
        assertThat(users.count()).isEqualTo(before + 1); // only the administrator this test added
    }

    // ------------------------------------------------------------------------------------------------ clean-up

    @Test
    void longExpiredSessionsAreDeletedAndRecentOnesKept() throws Exception {
        Session account = newCustomer();
        UserAuth user = users.findById(account.userId()).orElseThrow();
        for (String age : new String[] {"2 days", "2 hours"}) {
            jdbc.update("INSERT INTO refresh_tokens (token_hash, family_id, user_id, status, created_at, expires_at) "
                    + "VALUES (?, ?, ?, 'REVOKED', now() - interval '9 days', now() - ?::interval)",
                    UUID.randomUUID().toString().replace("-", "").repeat(2), UUID.randomUUID(), user.getId(), age);
        }
        long before = sessions.count();
        cleanup.purge();
        assertThat(sessions.count()).isEqualTo(before - 1);
        assertThat(refreshStatus(account)).as("live sessions are untouched").isEqualTo(200);
    }
}
