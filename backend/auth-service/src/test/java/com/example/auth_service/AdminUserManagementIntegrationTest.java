package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.auth_service.entity.AccountStatus;
import com.example.auth_service.entity.AuthProvider;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.support.AuthIntegrationBase;
import java.util.List;
import org.junit.jupiter.api.Test;

class AdminUserManagementIntegrationTest extends AuthIntegrationBase {

    private UserAuth customer(String name, String phone, AuthProvider provider) {
        UserAuth user = new UserAuth();
        user.setName(name);
        user.setEmail(uniqueEmail("list"));
        user.setPassword(provider == AuthProvider.LOCAL ? encoder.encode(PASSWORD) : null);
        user.setAuthProvider(provider);
        user.setPhone(phone);
        return users.save(user);
    }

    @Test
    void onlyAdministratorsCanUseTheUserEndpoints() throws Exception {
        Session customer = newCustomer();
        Session other = newCustomer();
        for (String path : new String[] {"/api/users", "/api/users/" + other.userId()}) {
            GET(path, customer).andExpect(status().isForbidden());
            GET(path, null).andExpect(status().isUnauthorized());
        }
        PATCH("/api/users/" + other.userId(), customer, "{\"name\":\"Hijacked\"}").andExpect(status().isForbidden());
        POST("/api/users/" + other.userId() + "/deactivate", customer, null).andExpect(status().isForbidden());
        POST("/api/users/" + other.userId() + "/activate", customer, null).andExpect(status().isForbidden());
        PATCH("/api/users/" + other.userId(), null, "{\"name\":\"Hijacked\"}").andExpect(status().isUnauthorized());
        assertThat(users.findById(other.userId()).orElseThrow().getName()).isEqualTo("Test Customer");
        // the old admin-only list endpoint keeps its guard too
        GET("/api/auth/users", customer).andExpect(status().isForbidden());
    }

    @Test
    void theListSearchesNamesEmailsAndPhonesAndFiltersByRoleStatusAndProvider() throws Exception {
        Session admin = newAdmin();
        String tag = "Zq" + System.nanoTime() % 100000;
        UserAuth local = customer("Meera " + tag, "+919811122233", AuthProvider.LOCAL);
        UserAuth google = customer("Ravi " + tag, "+919822233344", AuthProvider.GOOGLE);
        UserAuth off = customer("Dev " + tag, null, AuthProvider.LOCAL);
        off.setStatus(AccountStatus.DEACTIVATED);
        users.save(off);

        var all = body(GET("/api/users?q=" + tag.toLowerCase() + "&size=50", admin).andExpect(status().isOk()));
        assertThat(all.get("totalElements").asInt()).isEqualTo(3);
        assertThat(all.get("content").findValuesAsString("name")).containsExactlyInAnyOrder("Meera " + tag, "Ravi " + tag, "Dev " + tag);
        // phone by digits in any spelling, email, role, status, provider
        GET("/api/users?q=98 11 12 2233", admin).andExpect(jsonPath("$.content[0].email").value(local.getEmail()));
        GET("/api/users?q=" + google.getEmail().toUpperCase(), admin).andExpect(jsonPath("$.totalElements").value(1));
        GET("/api/users?q=" + tag + "&status=DEACTIVATED", admin).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Dev " + tag));
        GET("/api/users?q=" + tag + "&status=active&provider=google", admin).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].provider").value("GOOGLE"));
        GET("/api/users?q=" + tag + "&role=ADMIN", admin).andExpect(jsonPath("$.totalElements").value(0));
        assertThat(body(GET("/api/users?role=admin&size=100", admin)).get("totalElements").asInt()).isGreaterThanOrEqualTo(1);
        // paging
        GET("/api/users?q=" + tag + "&size=2&page=1", admin).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalPages").value(2));
        // bad filters
        for (String bad : new String[] {"status=nope", "provider=facebook", "size=0", "size=101", "page=-1"}) {
            GET("/api/users?" + bad, admin).andExpect(status().isBadRequest());
        }
        // no secrets in any admin response
        GET("/api/users?q=" + tag, admin).andExpect(content().string(not(containsString("password"))))
                .andExpect(content().string(not(containsString("googleSubject")))).andExpect(content().string(not(containsString("refresh"))));
    }

    @Test
    void theDetailShowsTheProfileAddressesAndTheAuditTrail() throws Exception {
        Session admin = newAdmin();
        Session customer = newCustomer();
        POST("/api/users/me/addresses", customer, """
                {"label":"Home","recipientName":"Asha Rao","phone":"9876543210","line1":"12 MG Road","city":"Bengaluru",
                 "state":"Karnataka","pincode":"560038"}""").andExpect(status().isCreated());
        PATCH("/api/users/me", customer, "{\"name\":\"Renamed By Me\"}").andExpect(status().isOk());

        GET("/api/users/" + customer.userId(), admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.email").value(customer.email()))
                .andExpect(jsonPath("$.profile.createdAt").exists())
                .andExpect(jsonPath("$.profile.lastLoginAt").exists())
                .andExpect(jsonPath("$.profile.provider").value("LOCAL"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.addresses[0].city").value("Bengaluru"))
                .andExpect(jsonPath("$.audit[0].action").value("PROFILE_UPDATED"))
                .andExpect(jsonPath("$.audit[0].actorEmail").value(customer.email()))
                .andExpect(content().string(not(containsString("googleSubject"))));
        GET("/api/users/999999999", admin).andExpect(status().isNotFound());
    }

    @Test
    void anAdminCanCorrectANameAndPhoneButNeverRolesEmailsOrPasswords() throws Exception {
        Session admin = newAdmin();
        Session customer = newCustomer();
        long version = body(GET("/api/users/" + customer.userId(), admin)).get("profile").get("version").asLong();
        PATCH("/api/users/" + customer.userId(), admin, """
                {"name":"Corrected Name","phone":"09876543210","version":%d,
                 "email":"takeover@example.com","role":"ROLE_ADMIN","password":"Takeover123"}""".formatted(version))
                .andExpect(status().isOk()).andExpect(jsonPath("$.profile.name").value("Corrected Name"))
                .andExpect(jsonPath("$.profile.phone").value("+919876543210"));
        UserAuth saved = users.findById(customer.userId()).orElseThrow();
        assertThat(saved.getEmail()).isEqualTo(customer.email());
        assertThat(saved.getRole()).isEqualTo("ROLE_USER");
        assertThat(encoder.matches(PASSWORD, saved.getPassword())).isTrue();
        // the change is attributed to the admin who made it
        GET("/api/users/" + customer.userId(), admin).andExpect(jsonPath("$.audit[0].action").value("ADMIN_PROFILE_UPDATED"))
                .andExpect(jsonPath("$.audit[0].actorEmail").value(admin.email()))
                .andExpect(jsonPath("$.audit[0].details").value(containsString("name")));
        // validation and staleness
        PATCH("/api/users/" + customer.userId(), admin, "{\"name\":\"X\"}").andExpect(status().isBadRequest());
        PATCH("/api/users/" + customer.userId(), admin, "{\"name\":\"Valid Name\",\"phone\":\"12345\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));
        PATCH("/api/users/" + customer.userId(), admin, "{\"name\":\"Late Edit\",\"version\":" + version + "}").andExpect(status().isConflict());
    }

    @Test
    void deactivatingAUserEndsTheirSessionsAndActivatingBringsThemBack() throws Exception {
        Session admin = newAdmin();
        Session customer = newCustomer();
        POST("/api/users/" + customer.userId() + "/deactivate", admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEACTIVATED"));
        assertThat(refreshStatus(customer)).isEqualTo(401);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login")
                .contentType("application/json").content("{\"email\":\"" + customer.email() + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isForbidden());
        GET("/api/users/me", customer).andExpect(status().isForbidden());
        POST("/api/users/" + customer.userId() + "/deactivate", admin, null).andExpect(status().isOk()); // idempotent

        POST("/api/users/" + customer.userId() + "/activate", admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        login(customer.email(), PASSWORD);
        GET("/api/users/" + customer.userId(), admin).andExpect(jsonPath("$.audit[*].action").value(org.hamcrest.Matchers.hasItems("ADMIN_DEACTIVATED", "ADMIN_ACTIVATED")))
                .andExpect(jsonPath("$.audit[0].actorEmail").value(admin.email()));
        POST("/api/users/999999999/deactivate", admin, null).andExpect(status().isNotFound());
    }

    @Test
    void anAdminCannotDeactivateThemselvesViaTheAdminEndpoint() throws Exception {
        Session admin = newAdmin();
        POST("/api/users/" + admin.userId() + "/deactivate", admin, null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("own account")));
        assertThat(users.findById(admin.userId()).orElseThrow().isActive()).isTrue();
    }

    @Test
    void theLastActiveAdministratorCannotRemoveThemselvesAndAStaleAdminTokenIsRefused() throws Exception {
        Session lone = newAdmin();
        // make `lone` the only active administrator for the duration of this test, and put the others back afterwards
        List<UserAuth> others = users.findAll().stream()
                .filter(u -> "ROLE_ADMIN".equals(u.getRole()) && u.isActive() && !u.getId().equals(lone.userId())).toList();
        others.forEach(u -> { u.setStatus(AccountStatus.DEACTIVATED); users.save(u); });
        try {
            assertThat(users.countByRoleAndStatus("ROLE_ADMIN", AccountStatus.ACTIVE)).isEqualTo(1);
            DELETE("/api/users/me", lone, "{\"password\":\"" + PASSWORD + "\"}").andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value(containsString("last active administrator")));
            assertThat(users.findById(lone.userId()).orElseThrow().isActive()).isTrue();

            // an administrator who has been deactivated keeps a token that still says ROLE_ADMIN for a few minutes;
            // the account endpoints must not honour it
            Session stale = newAdmin();
            deactivateDirectly(stale.email());
            POST("/api/users/" + lone.userId() + "/deactivate", stale, null).andExpect(status().isForbidden());
            PATCH("/api/users/" + lone.userId(), stale, "{\"name\":\"Nope Nope\"}").andExpect(status().isForbidden());
            assertThat(users.findById(lone.userId()).orElseThrow().isActive()).isTrue();
        } finally {
            others.forEach(u -> { UserAuth fresh = users.findById(u.getId()).orElseThrow(); fresh.setStatus(AccountStatus.ACTIVE); users.save(fresh); });
        }
    }
}
