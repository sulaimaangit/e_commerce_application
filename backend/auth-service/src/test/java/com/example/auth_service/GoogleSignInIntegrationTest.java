package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.auth_service.entity.AccountStatus;
import com.example.auth_service.entity.AuthProvider;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.repository.AuthRepo;
import com.example.auth_service.repository.RefreshTokenSessionRepo;
import com.example.auth_service.security.GoogleIdTokenVerifier;
import com.example.auth_service.support.GoogleTestTokens;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
class GoogleSignInIntegrationTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("app.google.client-id", () -> GoogleTestTokens.CLIENT_ID);
    }

    @TestConfiguration
    static class TrustTestKeys {
        @Bean @Primary GoogleIdTokenVerifier testGoogleVerifier() { return GoogleTestTokens.verifier(); }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthRepo users;
    @Autowired RefreshTokenSessionRepo sessions;
    @Autowired PasswordEncoder encoder;
    @Value("${app.jwt.secret}") String jwtSecret;

    private static String email() { return "g" + UUID.randomUUID().toString().substring(0, 8) + "@gmail.com"; }

    private ResultActions google(String idToken) throws Exception {
        return mvc.perform(post("/api/auth/google").contentType("application/json")
                .content("{\"idToken\":\"" + idToken + "\"}"));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private io.jsonwebtoken.Claims claims(String accessToken) {
        return Jwts.parser().verifyWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret))).build()
                .parseSignedClaims(accessToken).getPayload();
    }

    @Test
    void aNewGoogleUserBecomesAnOrdinaryCustomerWithTheNormalTokenAndRefreshCookie() throws Exception {
        String email = email();
        long sessionsBefore = sessions.count();
        var response = google(GoogleTestTokens.token().email(email).subject("sub-" + email).name("Asha Rao").build())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.name").value("Asha Rao"))
                .andExpect(jsonPath("$.token").isNotEmpty())
                // exactly the shape of a password login: the refresh token is only in the cookie
                .andExpect(content().string(not(containsString("refreshToken"))))
                .andReturn().getResponse();
        String cookie = response.getHeader("Set-Cookie");
        assertThat(cookie).contains("refreshToken=").contains("HttpOnly").contains("SameSite=Strict").contains("Path=/api/auth");
        assertThat(sessions.count()).isEqualTo(sessionsBefore + 1);

        UserAuth saved = users.findByEmail(email).orElseThrow();
        assertThat(saved.getRole()).isEqualTo("ROLE_USER");
        assertThat(saved.getAuthProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(saved.getPassword()).isNull();
        assertThat(saved.getGoogleSubject()).isEqualTo("sub-" + email);
        assertThat(saved.getAvatarUrl()).isEqualTo("https://lh3.googleusercontent.com/a/photo");
        assertThat(saved.getLastLoginAt()).isNotNull();
        assertThat(saved.isActive()).isTrue();

        var token = claims(body(mvc.perform(post("/api/auth/google").contentType("application/json")
                .content("{\"idToken\":\"" + GoogleTestTokens.token().email(email).subject("sub-" + email).build() + "\"}")))
                .get("token").asText());
        assertThat(token.get("role", String.class)).isEqualTo("ROLE_USER");
        assertThat(token.get("tokenType", String.class)).isEqualTo("access");
        assertThat(token.get("sid", String.class)).isNotBlank(); // which session this access token belongs to
        assertThat(token.getSubject()).isEqualTo(email);
    }

    @Test
    void signingInAgainFindsTheSameUserInsteadOfCreatingAnother() throws Exception {
        String email = email();
        String id = body(google(GoogleTestTokens.token().email(email).subject("again-" + email).build())).get("id").asText();
        long count = users.count();
        assertThat(body(google(GoogleTestTokens.token().email(email).subject("again-" + email).build())).get("id").asText())
                .isEqualTo(id);
        assertThat(users.count()).isEqualTo(count);
    }

    @Test
    void aVerifiedGoogleEmailLinksToTheExistingLocalAccountInsteadOfDuplicatingIt() throws Exception {
        String email = email();
        mvc.perform(post("/api/auth/register").contentType("application/json")
                .content("{\"name\":\"Local Person\",\"email\":\"" + email + "\",\"password\":\"StrongPass123\"}"))
                .andExpect(status().isCreated());
        long count = users.count();
        UserAuth before = users.findByEmail(email).orElseThrow();
        before.markEmailVerified(); // the owner of the inbox made this account; an unverified one is handed over instead
        users.save(before);

        google(GoogleTestTokens.token().email(email).subject("link-" + email).name("Different Display Name").build())
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(before.getId()));

        assertThat(users.count()).isEqualTo(count);
        UserAuth linked = users.findByEmail(email).orElseThrow();
        assertThat(linked.getGoogleSubject()).isEqualTo("link-" + email);
        assertThat(linked.getAuthProvider()).isEqualTo(AuthProvider.LOCAL);
        assertThat(linked.getName()).isEqualTo("Local Person"); // linking never rewrites the profile
        assertThat(linked.getPassword()).isNotNull();
        // the password still works after linking
        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"" + email + "\",\"password\":\"StrongPass123\"}")).andExpect(status().isOk());
    }

    @Test
    void googleCanNeverSignInToOrCreateAnAdministrator() throws Exception {
        String adminEmail = "boss" + UUID.randomUUID().toString().substring(0, 6) + "@gmail.com";
        UserAuth admin = new UserAuth();
        admin.setName("Boss");
        admin.setEmail(adminEmail);
        admin.setPassword(encoder.encode("AdminPass123"));
        admin.setRole("ROLE_ADMIN");
        users.save(admin);

        // an attacker who controls that Google address is refused, both by email and by an already-linked subject
        google(GoogleTestTokens.token().email(adminEmail).subject("evil-sub").build())
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(containsString("password")));
        assertThat(users.findByEmail(adminEmail).orElseThrow().getGoogleSubject()).isNull();
        admin = users.findByEmail(adminEmail).orElseThrow();
        admin.setGoogleSubject("already-linked");
        users.save(admin);
        google(GoogleTestTokens.token().email(adminEmail).subject("already-linked").build()).andExpect(status().isForbidden());

        // and a brand-new Google user is a customer no matter what the token claims
        String fresh = email();
        google(GoogleTestTokens.token().email(fresh).subject("fresh-" + fresh).name("Admin Administrator").build())
                .andExpect(status().isOk());
        assertThat(users.findByEmail(fresh).orElseThrow().getRole()).isEqualTo("ROLE_USER");
    }

    @Test
    void aGoogleOnlyAccountGetsAClearMessageWhenItTriesAPassword() throws Exception {
        String email = email();
        google(GoogleTestTokens.token().email(email).subject("only-" + email).build()).andExpect(status().isOk());
        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"" + email + "\",\"password\":\"whatever123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value(containsString("Continue with Google")));
    }

    @Test
    void deactivatedUsersCannotSignInByAnyRouteAndLoseTheirSessions() throws Exception {
        String email = email();
        String refreshCookie = google(GoogleTestTokens.token().email(email).subject("off-" + email).build())
                .andReturn().getResponse().getHeader("Set-Cookie");
        UserAuth user = users.findByEmail(email).orElseThrow();
        user.setStatus(AccountStatus.DEACTIVATED);
        user.setDeactivatedAt(Instant.now());
        users.save(user);

        google(GoogleTestTokens.token().email(email).subject("off-" + email).build())
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(containsString("deactivated")));
        // a local account with a password is blocked too, after its password is checked
        String local = email();
        mvc.perform(post("/api/auth/register").contentType("application/json")
                .content("{\"name\":\"Local Two\",\"email\":\"" + local + "\",\"password\":\"StrongPass123\"}")).andExpect(status().isCreated());
        UserAuth localUser = users.findByEmail(local).orElseThrow();
        localUser.setStatus(AccountStatus.DEACTIVATED);
        users.save(localUser);
        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"" + local + "\",\"password\":\"StrongPass123\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"" + local + "\",\"password\":\"wrong-password\"}")).andExpect(status().isUnauthorized());
        // an existing refresh cookie stops working
        String token = refreshCookie.substring(refreshCookie.indexOf('=') + 1, refreshCookie.indexOf(';'));
        mvc.perform(post("/api/auth/refresh").header("X-Requested-With", "XMLHttpRequest")
                .cookie(new jakarta.servlet.http.Cookie("refreshToken", token))).andExpect(status().isUnauthorized());
    }

    @Test
    void invalidGoogleCredentialsAreRejectedWithoutCreatingAnything() throws Exception {
        long count = users.count();
        String email = email();
        var bad = new String[] {
                GoogleTestTokens.token().email(email).audience("another-app").build(),
                GoogleTestTokens.token().email(email).expires(Instant.now().minusSeconds(900)).build(),
                GoogleTestTokens.token().email(email).emailVerified(false).build(),
                GoogleTestTokens.token().email(email).issuer("https://evil.example").build(),
                GoogleTestTokens.token().email(email).signedByStranger().build(),
                "garbage"};
        for (String token : bad) {
            google(token).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                    .andExpect(jsonPath("$.traceId").exists());
        }
        mvc.perform(post("/api/auth/google").contentType("application/json").content("{}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("idToken"));
        mvc.perform(post("/api/auth/google").contentType("application/json").content("{\"idToken\":\"\"}"))
                .andExpect(status().isBadRequest());
        assertThat(users.count()).isEqualTo(count);
    }

    @Test
    void aLongOrMissingGoogleNameAndAnUnsafeAvatarAreHandledSafely() throws Exception {
        String email = email();
        google(GoogleTestTokens.token().email(email).subject("odd-" + email).name(null).picture("http://insecure.example/p.png").build())
                .andExpect(status().isOk());
        UserAuth saved = users.findByEmail(email).orElseThrow();
        assertThat(saved.getName()).isEqualTo(email.substring(0, email.indexOf('@')));
        assertThat(saved.getAvatarUrl()).isNull();
        String email2 = email();
        google(GoogleTestTokens.token().email(email2).subject("long-" + email2).name("N".repeat(300)).build()).andExpect(status().isOk());
        assertThat(users.findByEmail(email2).orElseThrow().getName()).hasSize(100);
    }

    @Test
    void theConfigEndpointIsPublicAndNeverExposesSecrets() throws Exception {
        mvc.perform(get("/api/auth/config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.googleEnabled").value(true))
                .andExpect(jsonPath("$.googleClientId").value(GoogleTestTokens.CLIENT_ID))
                .andExpect(content().string(not(containsString("secret"))));
        // responses never carry the password hash or Google's subject
        String email = email();
        String token = body(google(GoogleTestTokens.token().email(email).subject("leak-sub").build())).get("token").asText();
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("leak-sub"))))
                .andExpect(content().string(not(containsString("password"))));
    }
}
