package com.example.auth_service.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.example.auth_service.entity.AccountStatus;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.repository.AuthRepo;
import com.example.auth_service.repository.EmailTokenRepo;
import com.example.auth_service.service.EmailTokenService;
import java.time.Instant;
import com.example.auth_service.repository.RefreshTokenSessionRepo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Real PostgreSQL, the whole web stack, and helpers to create users and sign them in. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@Import({GoogleTestConfig.class, RecordingMailConfig.class})
public abstract class AuthIntegrationBase {
    public static final String BOOTSTRAP_EMAIL = "root@rigforge.test";
    public static final String PASSWORD = "StrongPass123";

    /**
     * One database for every subclass in the run. Spring caches the application context between test classes, so a
     * container that each class stopped and restarted would leave the cached context pointing at a dead one.
     * It is started once and removed by Testcontainers when the JVM exits.
     */
    protected static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    static {
        if (DockerClientFactory.instance().isDockerAvailable()) postgres.start();
    }

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("eureka.client.enabled", () -> false);
        registry.add("app.google.client-id", () -> GoogleTestTokens.CLIENT_ID);
        registry.add("app.bootstrap-admin.email", () -> BOOTSTRAP_EMAIL);
        registry.add("app.mail.async", () -> false);          // send inline so tests can read the mail at once
        registry.add("app.mail.retry-backoff-ms", () -> 0);
        registry.add("app.base-url", () -> "https://shop.rigforge.test");
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected AuthRepo users;
    @Autowired protected RefreshTokenSessionRepo sessions;
    @Autowired protected PasswordEncoder encoder;
    @Autowired protected RecordingMailSender mail;
    @Autowired protected EmailTokenRepo emailTokens;
    @Autowired protected org.springframework.jdbc.core.JdbcTemplate jdbc;

    /** A signed-in browser session: the access token and the refresh cookie value. */
    public record Session(Long userId, String email, String token, String refreshCookie) { }

    protected static String uniqueEmail(String prefix) {
        return prefix + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    protected Session register(String name, String email) throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json")
                .content("{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andReturn();
        return login(email, PASSWORD);
    }

    protected Session login(String email, String password) throws Exception {
        var response = mvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")).andReturn().getResponse();
        JsonNode body = json.readTree(response.getContentAsString());
        String cookie = response.getHeader("Set-Cookie");
        String value = cookie == null ? null : cookie.substring(cookie.indexOf('=') + 1, cookie.indexOf(';'));
        return new Session(body.get("id").asLong(), email, body.get("token").asText(), value);
    }

    protected Session newCustomer() throws Exception {
        return register("Test Customer", uniqueEmail("cust"));
    }

    /** An administrator created directly, because no API path may create one. */
    protected Session newAdmin() throws Exception {
        UserAuth admin = new UserAuth();
        admin.setName("Test Admin");
        admin.setEmail(uniqueEmail("admin"));
        admin.setPassword(encoder.encode(PASSWORD));
        admin.setRole("ROLE_ADMIN");
        users.save(admin);
        return login(admin.getEmail(), PASSWORD);
    }

    /** An account created through Google: no password at all. */
    protected Session newGoogleOnly() throws Exception {
        String email = uniqueEmail("g");
        String token = GoogleTestTokens.token().email(email).subject("sub-" + email).name("Google Person").build();
        var response = mvc.perform(post("/api/auth/google").contentType("application/json")
                .content("{\"idToken\":\"" + token + "\"}")).andReturn().getResponse();
        JsonNode body = json.readTree(response.getContentAsString());
        String cookie = response.getHeader("Set-Cookie");
        return new Session(body.get("id").asLong(), email, body.get("token").asText(),
                cookie.substring(cookie.indexOf('=') + 1, cookie.indexOf(';')));
    }

    protected ResultActions call(MockHttpServletRequestBuilder request, Session who, String body) throws Exception {
        if (who != null) request = request.header("Authorization", "Bearer " + who.token());
        if (body != null) request = request.contentType("application/json").content(body);
        return mvc.perform(request);
    }

    protected ResultActions GET(String path, Session who) throws Exception { return call(get(path), who, null); }
    protected ResultActions POST(String path, Session who, String body) throws Exception { return call(post(path), who, body); }
    protected ResultActions PATCH(String path, Session who, String body) throws Exception { return call(patch(path), who, body); }
    protected ResultActions PUT(String path, Session who, String body) throws Exception { return call(put(path), who, body); }
    protected ResultActions DELETE(String path, Session who, String body) throws Exception { return call(delete(path), who, body); }

    protected JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    /** Whether the refresh cookie still produces a new session. */
    protected int refreshStatus(Session session) throws Exception {
        return mvc.perform(post("/api/auth/refresh").header("X-Requested-With", "XMLHttpRequest")
                .cookie(new Cookie("refreshToken", session.refreshCookie()))).andReturn().getResponse().getStatus();
    }

    /** A public (no sign-in) JSON POST, as a link opened from an email would make. */
    protected ResultActions ANON_POST(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType("application/json").content(body));
    }

    protected static String tokenBody(String token) {
        return "{\"token\":\"" + token + "\"}";
    }

    /** The claims of an access token, read without verifying it (tests only). */
    protected JsonNode claims(String accessToken) throws Exception {
        byte[] payload = java.util.Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]);
        return json.readTree(payload);
    }

    /** Pretends the user's emailed tokens of one kind were issued {@code seconds} ago (created_at is not updatable via JPA). */
    protected void ageTokens(Long userId, String purpose, int seconds) {
        jdbc.update("UPDATE email_token SET created_at = created_at - make_interval(secs => ?) WHERE user_id = ? AND purpose = ?",
                seconds, userId, purpose);
    }

    /** Makes an emailed token look expired, as if the user had waited too long. */
    protected void expire(String rawToken) {
        var token = emailTokens.findByTokenHash(EmailTokenService.hash(rawToken)).orElseThrow();
        token.setExpiresAt(Instant.now().minusSeconds(5));
        emailTokens.save(token);
    }

    /** Completes the emailed verification link for a user, as clicking it would. */
    protected void verifyEmail(String email) throws Exception {
        mvc.perform(post("/api/auth/verify-email").contentType("application/json")
                .content("{\"token\":\"" + mail.tokenOf(email, "VERIFY_EMAIL") + "\"}")).andReturn();
    }

    /** A registered customer whose email has been verified, with a fresh sign-in (so the token says so). */
    protected Session newVerifiedCustomer() throws Exception {
        String email = uniqueEmail("ver");
        register("Verified Customer", email);
        verifyEmail(email);
        return login(email, PASSWORD);
    }

    protected void deactivateDirectly(String email) {
        UserAuth user = users.findByEmail(email).orElseThrow();
        user.setStatus(AccountStatus.DEACTIVATED);
        users.save(user);
    }
}
