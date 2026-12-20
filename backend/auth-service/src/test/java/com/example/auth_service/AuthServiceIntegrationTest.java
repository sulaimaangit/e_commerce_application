package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.auth_service.entity.RefreshTokenSession;
import com.example.auth_service.entity.RefreshTokenStatus;
import com.example.auth_service.repository.RefreshTokenSessionRepo;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
class AuthServiceIntegrationTest {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("eureka.client.enabled", () -> false);
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    RefreshTokenSessionRepo refreshTokens;

    @Value("${app.jwt.secret}")
    String jwtSecret;

    @Test
    void registrationAndLoginReturnAccessTokenAndSetHttpOnlyRefreshCookie() throws Exception {
        String email = uniqueEmail();
        long sessionCount = refreshTokens.count();
        var registration = mockMvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("""
                                {"name":"Integration User","email":"%s","password":"StrongPass123"}
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse();
        assertThat(registration.getContentAsString()).contains("\"token\"").doesNotContain("\"refreshToken\"");
        assertCookie(registration.getHeader("Set-Cookie"));
        assertThat(refreshTokens.count()).isEqualTo(sessionCount + 1);

        var login = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("""
                                {"email":"%s","password":"StrongPass123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        assertCookie(login.getHeader("Set-Cookie"));
        assertThat(login.getContentAsString()).contains("\"token\"").doesNotContain("\"refreshToken\"");
        String accessToken = extractJsonValue(login.getContentAsString(), "token");

        String profile = mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(profile).contains(email);
    }

    @Test
    void refreshRotatesCookieAndReuseRevokesTheTokenFamily() throws Exception {
        String oldToken = registerAndGetRefreshToken(uniqueEmail());
        var refresh = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("refreshToken", oldToken))
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        String newToken = cookieValue(refresh.getHeader("Set-Cookie"));
        assertThat(newToken).isNotEqualTo(oldToken);
        assertThat(refresh.getContentAsString()).doesNotContain("\"refreshToken\"");

        RefreshTokenSession oldSession = refreshTokens.findById(hash(oldToken)).orElseThrow();
        RefreshTokenSession newSession = refreshTokens.findById(hash(newToken)).orElseThrow();
        assertThat(oldSession.getStatus()).isEqualTo(RefreshTokenStatus.ROTATED);
        assertThat(newSession.getStatus()).isEqualTo(RefreshTokenStatus.ACTIVE);

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("refreshToken", oldToken))
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        assertThat(refreshTokens.findById(hash(newToken)).orElseThrow().getStatus())
                .isEqualTo(RefreshTokenStatus.REVOKED);
    }

    @Test
    void refreshRequiresCsrfHeaderAndKeepsCookieUsableWhenHeaderIsMissing() throws Exception {
        String refreshToken = registerAndGetRefreshToken(uniqueEmail());
        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie("refreshToken", refreshToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("refreshToken", refreshToken))
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isOk());
    }

    @Test
    void logoutRevokesRefreshTokenAndClearsCookie() throws Exception {
        String refreshToken = registerAndGetRefreshToken(uniqueEmail());
        var logout = mockMvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie("refreshToken", refreshToken)))
                .andExpect(status().isNoContent())
                .andReturn().getResponse();
        assertThat(logout.getHeader("Set-Cookie"))
                .contains("refreshToken=", "HttpOnly", "SameSite=Strict", "Path=/api/auth", "Max-Age=0");
        assertThat(refreshTokens.findById(hash(refreshToken)).orElseThrow().getStatus())
                .isEqualTo(RefreshTokenStatus.REVOKED);
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("refreshToken", refreshToken))
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void expiredRefreshTokenReturnsSharedUnauthorizedError() throws Exception {
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("refreshToken", expiredRefreshToken()))
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.fieldErrors").isArray())
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void preexistingBodyRefreshTokenWithoutFamilyClaimCanRotateOnce() throws Exception {
        String email = uniqueEmail();
        registerAndGetRefreshToken(email);
        String legacyToken = legacyRefreshToken(email);

        var refresh = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("refreshToken", legacyToken))
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        String newToken = cookieValue(refresh.getHeader("Set-Cookie"));
        assertThat(refreshTokens.findById(hash(legacyToken)).orElseThrow().getStatus())
                .isEqualTo(RefreshTokenStatus.ROTATED);

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("refreshToken", legacyToken))
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isUnauthorized());
        assertThat(refreshTokens.findById(hash(newToken)).orElseThrow().getStatus())
                .isEqualTo(RefreshTokenStatus.REVOKED);
    }

    private String registerAndGetRefreshToken(String email) throws Exception {
        var response = mockMvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("""
                                {"name":"Integration User","email":"%s","password":"StrongPass123"}
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse();
        assertCookie(response.getHeader("Set-Cookie"));
        return cookieValue(response.getHeader("Set-Cookie"));
    }

    private String uniqueEmail() {
        return "integration-" + UUID.randomUUID() + "@example.com";
    }

    private void assertCookie(String setCookie) {
        assertThat(setCookie).contains("HttpOnly", "SameSite=Strict", "Path=/api/auth", "Max-Age=604800")
                .doesNotContain("Secure");
    }

    private String cookieValue(String setCookie) {
        return setCookie.substring("refreshToken=".length(), setCookie.indexOf(';'));
    }

    private String hash(String token) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8)));
    }

    private String expiredRefreshToken() {
        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret));
        Instant now = Instant.now();
        return Jwts.builder()
                .subject("expired@example.com")
                .claim("tokenType", "refresh")
                .claim("familyId", UUID.randomUUID().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now.minusSeconds(120)))
                .expiration(Date.from(now.minusSeconds(60)))
                .signWith(key)
                .compact();
    }

    private String legacyRefreshToken(String email) {
        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret));
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(email)
                .claim("tokenType", "refresh")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .signWith(key)
                .compact();
    }

    private String extractJsonValue(String json, String name) {
        return json.replaceAll("(?s).*\\\"" + name + "\\\"\\s*:\\s*\\\"([^\\\"]+)\\\".*", "$1");
    }
}
