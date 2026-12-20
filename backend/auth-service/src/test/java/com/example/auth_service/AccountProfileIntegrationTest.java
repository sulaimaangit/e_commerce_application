package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.support.AuthIntegrationBase;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.List;
import org.junit.jupiter.api.Test;

class AccountProfileIntegrationTest extends AuthIntegrationBase {

    @Test
    void theProfileShowsTheOwnersAccountAndNeverSecrets() throws Exception {
        Session me = newCustomer();
        GET("/api/users/me", me).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(me.userId()))
                .andExpect(jsonPath("$.email").value(me.email()))
                .andExpect(jsonPath("$.role").value("ROLE_USER"))
                .andExpect(jsonPath("$.provider").value("LOCAL"))
                .andExpect(jsonPath("$.hasPassword").value(true))
                .andExpect(jsonPath("$.googleLinked").value(false))
                .andExpect(jsonPath("$.phone").doesNotExist())
                .andExpect(content().string(not(containsString("password\""))))
                .andExpect(content().string(not(containsString("googleSubject"))))
                .andExpect(content().string(not(containsString("refresh"))));
        GET("/api/users/me", null).andExpect(status().isUnauthorized());
    }

    @Test
    void updatingTheProfileNormalisesTheIndianPhoneNumberAndKeepsEmailAndRole() throws Exception {
        Session me = newCustomer();
        long version = body(GET("/api/users/me", me)).get("version").asLong();
        PATCH("/api/users/me", me, """
                {"name":"  Asha Rao ","phone":"+91 98765-43210","avatarUrl":"https://img.example.com/a.png","version":%d,
                 "email":"hacker@example.com","role":"ROLE_ADMIN","password":"x"}""".formatted(version))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Asha Rao"))
                .andExpect(jsonPath("$.phone").value("+919876543210"))
                .andExpect(jsonPath("$.avatarUrl").value("https://img.example.com/a.png"))
                .andExpect(jsonPath("$.email").value(me.email()))
                .andExpect(jsonPath("$.role").value("ROLE_USER"));
        assertThat(users.findById(me.userId()).orElseThrow().getRole()).isEqualTo("ROLE_USER");
        // the same number in every common spelling lands in one canonical form
        for (String spelling : new String[] {"9876543210", "09876543210", "919876543210", "+919876543210", "98765 43210", "(+91) 98765.43210"}) {
            PATCH("/api/users/me", me, "{\"name\":\"Asha Rao\",\"phone\":\"" + spelling + "\"}")
                    .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value("+919876543210"));
        }
        // blank clears the optional fields
        PATCH("/api/users/me", me, "{\"name\":\"Asha Rao\",\"phone\":\"  \",\"avatarUrl\":\"\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").doesNotExist()).andExpect(jsonPath("$.avatarUrl").doesNotExist());
    }

    @Test
    void invalidProfileValuesComeBackAsFieldErrors() throws Exception {
        Session me = newCustomer();
        for (String phone : new String[] {"0221234567", "5876543210", "98765", "+14155552671", "abcdefghij", "98765432101", "+91 12345 67890"}) {
            PATCH("/api/users/me", me, "{\"name\":\"Asha\",\"phone\":\"" + phone + "\"}")
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));
        }
        PATCH("/api/users/me", me, "{\"name\":\"A\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        PATCH("/api/users/me", me, "{\"name\":\"" + "N".repeat(101) + "\"}").andExpect(status().isBadRequest());
        PATCH("/api/users/me", me, "{\"name\":\"  \"}").andExpect(status().isBadRequest());
        PATCH("/api/users/me", me, "{}").andExpect(status().isBadRequest());
        for (String avatar : new String[] {"http://insecure.example/a.png", "javascript:alert(1)", "https://", "https://exa mple.com/a.png", "ftp://x.example/a"}) {
            PATCH("/api/users/me", me, "{\"name\":\"Asha\",\"avatarUrl\":\"" + avatar + "\"}")
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("avatarUrl"));
        }
        // several problems are reported together
        var both = body(PATCH("/api/users/me", me, "{\"name\":\"Asha\",\"phone\":\"123\",\"avatarUrl\":\"http://x.example\"}"));
        assertThat(both.get("fieldErrors")).hasSize(2);
        // nothing was saved by any of the failed attempts
        assertThat(users.findById(me.userId()).orElseThrow().getName()).isEqualTo("Test Customer");
    }

    @Test
    void aStaleFormIsRefusedWith409AndConcurrentEditsCannotBothWin() throws Exception {
        Session me = newCustomer();
        long v = body(GET("/api/users/me", me)).get("version").asLong();
        PATCH("/api/users/me", me, "{\"name\":\"First Edit\",\"version\":" + v + "}").andExpect(status().isOk());
        PATCH("/api/users/me", me, "{\"name\":\"Stale Edit\",\"version\":" + v + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT")).andExpect(jsonPath("$.message").value(containsString("Reload")));
        assertThat(users.findById(me.userId()).orElseThrow().getName()).isEqualTo("First Edit");

        // two submissions from the same loaded form at the same moment: exactly one is accepted
        long current = body(GET("/api/users/me", me)).get("version").asLong();
        var pool = Executors.newFixedThreadPool(2);
        var go = new CountDownLatch(1);
        List<Callable<Integer>> both = List.of(
                () -> { go.await(); return PATCH("/api/users/me", me, "{\"name\":\"Racer A\",\"version\":" + current + "}").andReturn().getResponse().getStatus(); },
                () -> { go.await(); return PATCH("/api/users/me", me, "{\"name\":\"Racer B\",\"version\":" + current + "}").andReturn().getResponse().getStatus(); });
        var results = both.stream().map(pool::submit).toList();
        go.countDown();
        List<Integer> statuses = List.of(results.get(0).get(), results.get(1).get());
        pool.shutdown();
        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
    }

    @Test
    void aDeactivatedAccountsOldTokenStopsWorkingOnAccountEndpoints() throws Exception {
        Session me = newCustomer();
        deactivateDirectly(me.email());
        GET("/api/users/me", me).andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(containsString("deactivated")));
        PATCH("/api/users/me", me, "{\"name\":\"Still Me\"}").andExpect(status().isForbidden());
        GET("/api/users/me/addresses", me).andExpect(status().isForbidden());
    }

    @Test
    void theStatesListIsTheFixedSetOfThirtySixAndNeedsSignIn() throws Exception {
        Session me = newCustomer();
        var states = body(GET("/api/users/states", me));
        assertThat(states).hasSize(36);
        assertThat(states.toString()).contains("Karnataka", "Delhi", "Ladakh", "Puducherry", "West Bengal");
        GET("/api/users/states", null).andExpect(status().isUnauthorized());
    }

    @Test
    void oneAccountCanNeverReadOrChangeAnothers() throws Exception {
        Session alice = newCustomer();
        Session bob = newCustomer();
        PATCH("/api/users/me", alice, "{\"name\":\"Alice A\"}").andExpect(status().isOk());
        assertThat(users.findById(bob.userId()).map(UserAuth::getName).orElseThrow()).isEqualTo("Test Customer");
        GET("/api/users/" + bob.userId(), alice).andExpect(status().isForbidden()); // the admin route, not theirs
        PATCH("/api/users/" + bob.userId(), alice, "{\"name\":\"Hijacked\"}").andExpect(status().isForbidden());
    }
}
