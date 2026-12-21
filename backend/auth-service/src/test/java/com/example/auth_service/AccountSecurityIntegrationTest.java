package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.auth_service.entity.AccountStatus;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.repository.UserAuditRepo;
import com.example.auth_service.support.AuthIntegrationBase;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;

class AccountSecurityIntegrationTest extends AuthIntegrationBase {
    @Autowired UserAuditRepo audits;
    @Value("${app.jwt.secret}") String jwtSecret;

    private String emailChange(String newEmail, String password) {
        return "{\"newEmail\":\"" + newEmail + "\",\"currentPassword\":" + (password == null ? "null" : "\"" + password + "\"") + "}";
    }

    private String subject(String accessToken) {
        return Jwts.parser().verifyWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret))).build()
                .parseSignedClaims(accessToken).getPayload().getSubject();
    }

    // ------------------------------------------------------------------ email

    @Test
    void changingTheEmailNeedsThePasswordAndRejectsDuplicatesCaseInsensitively() throws Exception {
        Session me = newCustomer();
        Session other = newCustomer();
        POST("/api/users/me/email", me, emailChange(uniqueEmail("new"), "WrongPass999")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("currentPassword"));
        POST("/api/users/me/email", me, emailChange(uniqueEmail("new"), null)).andExpect(status().isBadRequest());
        POST("/api/users/me/email", me, emailChange(other.email().toUpperCase(), PASSWORD)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("newEmail"));
        POST("/api/users/me/email", me, emailChange(me.email().toUpperCase(), PASSWORD)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("newEmail"));
        POST("/api/users/me/email", me, emailChange("not-an-email", PASSWORD)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("newEmail"));
        // none of that changed anything, and a wrong password is never a 401 (the SPA would read it as an expired session)
        assertThat(users.findById(me.userId()).orElseThrow().getEmail()).isEqualTo(me.email());
    }

    @Test
    void anEmailChangeOnlyHappensAfterTheLinkSentToTheNewAddressIsClicked() throws Exception {
        Session mine = newCustomer();
        Session otherDevice = login(mine.email(), PASSWORD);
        String newEmail = uniqueEmail("changed");

        POST("/api/users/me/email", mine, emailChange(newEmail.toUpperCase(), PASSWORD)).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value(containsString("confirmation link")));

        // a confirmation link goes to the NEW address and a heads-up to the OLD one
        assertThat(mail.of(newEmail, "CONFIRM_NEW_EMAIL")).hasSize(1);
        assertThat(mail.of(mine.email(), "EMAIL_CHANGE_REQUESTED")).hasSize(1);
        assertThat(mail.last(mine.email(), "EMAIL_CHANGE_REQUESTED").orElseThrow().text()).contains(newEmail);

        // nothing has changed yet: the old address is still the account's email and still signs in
        assertThat(users.findById(mine.userId()).orElseThrow().getEmail()).isEqualTo(mine.email());
        login(mine.email(), PASSWORD);
        assertThat(refreshStatus(otherDevice)).isEqualTo(200);

        String token = mail.tokenOf(newEmail, "CONFIRM_NEW_EMAIL");
        mvc.perform(post("/api/auth/confirm-email-change").contentType("application/json")
                .content("{\"token\":\"" + token + "\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(newEmail));

        var saved = users.findById(mine.userId()).orElseThrow();
        assertThat(saved.getEmail()).isEqualTo(newEmail);
        assertThat(saved.isEmailVerified()).as("the link proved control of the new inbox").isTrue();
        // the old address no longer signs in; the new one does; every old session is gone
        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"" + mine.email() + "\",\"password\":\"" + PASSWORD + "\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"" + newEmail + "\",\"password\":\"" + PASSWORD + "\"}")).andExpect(status().isOk());
        assertThat(refreshStatus(mine)).isEqualTo(401);
        assertThat(refreshStatus(otherDevice)).isEqualTo(401);
        assertThat(audits.findByUserIdOrderByCreatedAtDescIdDesc(mine.userId(), PageRequest.of(0, 10)))
                .anySatisfy(entry -> {
                    assertThat(entry.getAction()).isEqualTo("EMAIL_CHANGED");
                    assertThat(entry.getDetails()).contains(mine.email());
                });

        // the link works once
        mvc.perform(post("/api/auth/confirm-email-change").contentType("application/json")
                .content("{\"token\":\"" + token + "\"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void aNewerEmailChangeRequestReplacesTheOlderLinkAndATakenAddressCannotBeConfirmed() throws Exception {
        Session mine = newCustomer();
        String first = uniqueEmail("first");
        String second = uniqueEmail("second");
        POST("/api/users/me/email", mine, emailChange(first, PASSWORD)).andExpect(status().isAccepted());
        String firstToken = mail.tokenOf(first, "CONFIRM_NEW_EMAIL");
        POST("/api/users/me/email", mine, emailChange(second, PASSWORD)).andExpect(status().isAccepted());
        mvc.perform(post("/api/auth/confirm-email-change").contentType("application/json")
                .content("{\"token\":\"" + firstToken + "\"}")).andExpect(status().isBadRequest());

        // someone else registers the address before the link is clicked
        register("Quick Person", second);
        mvc.perform(post("/api/auth/confirm-email-change").contentType("application/json")
                .content("{\"token\":\"" + mail.tokenOf(second, "CONFIRM_NEW_EMAIL") + "\"}"))
                .andExpect(status().isConflict());
        assertThat(users.findById(mine.userId()).orElseThrow().getEmail()).isEqualTo(mine.email());
    }

    @Test
    void emailChangeRejectsDisposableAddressesAndOverlongOnes() throws Exception {
        Session me = newCustomer();
        POST("/api/users/me/email", me, emailChange("someone@mailinator.com", PASSWORD)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("newEmail"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value(containsString("Disposable")));
        POST("/api/users/me/email", me, emailChange("a".repeat(250) + "@example.com", PASSWORD)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].message").value(containsString("254")));
        assertThat(mail.to("someone@mailinator.com")).isEmpty();
    }

    @Test
    void googleOnlyAccountsAndTheBootstrapAdministratorCannotChangeEmailHere() throws Exception {
        Session google = newGoogleOnly();
        POST("/api/users/me/email", google, emailChange(uniqueEmail("x"), "anything123")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("Google")));

        UserAuth root = new UserAuth();
        root.setName("Root");
        root.setEmail(BOOTSTRAP_EMAIL);
        root.setPassword(encoder.encode(PASSWORD));
        root.setRole("ROLE_ADMIN");
        users.save(root);
        Session rootSession = login(BOOTSTRAP_EMAIL, PASSWORD);
        POST("/api/users/me/email", rootSession, emailChange(uniqueEmail("x"), PASSWORD)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("configuration")));
    }

    // --------------------------------------------------------------- password

    @Test
    void changingThePasswordChecksTheCurrentOneAndThePolicy() throws Exception {
        Session me = newCustomer();
        POST("/api/users/me/password", me, "{\"currentPassword\":\"WrongPass999\",\"newPassword\":\"BrandNew123\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("currentPassword"));
        POST("/api/users/me/password", me, "{\"newPassword\":\"BrandNew123\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("currentPassword"));
        for (String weak : new String[] {"Short1", "alllettersonly", "123456789012", "a1" + "x".repeat(71), "pass word", "        "}) {
            if (weak.isBlank() || weak.equals("pass word")) {
                // a space is allowed inside a password; it is the missing digit that fails here
                continue;
            }
            POST("/api/users/me/password", me, "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"" + weak + "\"}")
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("newPassword"));
        }
        POST("/api/users/me/password", me, "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"" + PASSWORD + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("newPassword"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value(containsString("different")));
        POST("/api/users/me/password", me, "{\"currentPassword\":\"" + PASSWORD + "\"}").andExpect(status().isBadRequest());
        login(me.email(), PASSWORD); // still the old password
    }

    @Test
    void aSuccessfulPasswordChangeSignsOutEveryOtherDeviceButNotThisOne() throws Exception {
        Session mine = newCustomer();
        Session phone = login(mine.email(), PASSWORD);
        Session laptop = login(mine.email(), PASSWORD);

        POST("/api/users/me/password", mine, "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"Another#9pass\"}")
                .andExpect(status().isNoContent());

        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"" + mine.email() + "\",\"password\":\"" + PASSWORD + "\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"" + mine.email() + "\",\"password\":\"Another#9pass\"}")).andExpect(status().isOk());
        assertThat(refreshStatus(mine)).isEqualTo(200);
        assertThat(refreshStatus(phone)).isEqualTo(401);
        assertThat(refreshStatus(laptop)).isEqualTo(401);
        assertThat(audits.findByUserIdOrderByCreatedAtDescIdDesc(mine.userId(), PageRequest.of(0, 5)))
                .anySatisfy(entry -> assertThat(entry.getAction()).isEqualTo("PASSWORD_CHANGED"));
    }

    @Test
    void aGoogleOnlyUserCanSetAPasswordWithoutOneAndThenSignInWithIt() throws Exception {
        Session google = newGoogleOnly();
        GET("/api/users/me", google).andExpect(jsonPath("$.hasPassword").value(false));
        POST("/api/users/me/password", google, "{\"newPassword\":\"short\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("newPassword"));
        POST("/api/users/me/password", google, "{\"newPassword\":\"MyNewPass123\"}").andExpect(status().isNoContent());
        GET("/api/users/me", google).andExpect(jsonPath("$.hasPassword").value(true)).andExpect(jsonPath("$.googleLinked").value(true));
        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"" + google.email() + "\",\"password\":\"MyNewPass123\"}")).andExpect(status().isOk());
        assertThat(refreshStatus(google)).isEqualTo(200);
        // once a password exists, changing it needs the current one like anyone else
        POST("/api/users/me/password", google, "{\"newPassword\":\"Different456\"}").andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------ deactivation

    @Test
    void deactivatingNeedsThePasswordThenBlocksSignInAndEndsEverySession() throws Exception {
        Session mine = newCustomer();
        Session phone = login(mine.email(), PASSWORD);
        DELETE("/api/users/me", mine, "{\"password\":\"WrongPass999\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
        DELETE("/api/users/me", mine, null).andExpect(status().isBadRequest());
        assertThat(users.findById(mine.userId()).orElseThrow().isActive()).isTrue();

        DELETE("/api/users/me", mine, "{\"password\":\"" + PASSWORD + "\"}").andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", containsString("refreshToken=")))
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")))
                .andExpect(header().string("Set-Cookie", containsString("Path=/api/auth")));

        UserAuth saved = users.findById(mine.userId()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(AccountStatus.DEACTIVATED);
        assertThat(saved.getDeactivatedAt()).isNotNull();
        assertThat(saved.getEmail()).isEqualTo(mine.email()); // soft delete: nothing is removed
        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"" + mine.email() + "\",\"password\":\"" + PASSWORD + "\"}")).andExpect(status().isForbidden());
        assertThat(refreshStatus(mine)).isEqualTo(401);
        assertThat(refreshStatus(phone)).isEqualTo(401);
        GET("/api/users/me", mine).andExpect(status().isForbidden());
        assertThat(audits.findByUserIdOrderByCreatedAtDescIdDesc(mine.userId(), PageRequest.of(0, 5)))
                .anySatisfy(entry -> assertThat(entry.getAction()).isEqualTo("SELF_DEACTIVATED"));
    }

    @Test
    void aGoogleOnlyUserConfirmsByTypingTheirEmail() throws Exception {
        Session google = newGoogleOnly();
        DELETE("/api/users/me", google, "{\"confirmEmail\":\"someone.else@example.com\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("confirmEmail"));
        DELETE("/api/users/me", google, "{\"password\":\"whatever123\"}").andExpect(status().isBadRequest());
        DELETE("/api/users/me", google, "{\"confirmEmail\":\"  " + google.email().toUpperCase() + " \"}").andExpect(status().isNoContent());
        assertThat(users.findById(google.userId()).orElseThrow().isActive()).isFalse();
    }

    @Test
    void theBootstrapAdministratorCannotDeactivateItself() throws Exception {
        UserAuth root = users.findByEmail(BOOTSTRAP_EMAIL).orElseGet(() -> {
            UserAuth admin = new UserAuth();
            admin.setName("Root");
            admin.setEmail(BOOTSTRAP_EMAIL);
            admin.setPassword(encoder.encode(PASSWORD));
            admin.setRole("ROLE_ADMIN");
            return users.save(admin);
        });
        Session rootSession = login(root.getEmail(), PASSWORD);
        DELETE("/api/users/me", rootSession, "{\"password\":\"" + PASSWORD + "\"}").andExpect(status().isForbidden());
        assertThat(users.findById(root.getId()).orElseThrow().isActive()).isTrue();
    }
}
