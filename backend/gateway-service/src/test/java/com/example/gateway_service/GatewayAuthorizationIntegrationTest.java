package com.example.gateway_service;

import static org.assertj.core.api.Assertions.assertThat;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.net.NoRouteToHostException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "eureka.client.enabled=false")
class GatewayAuthorizationIntegrationTest {

    @LocalServerPort
    int port;

    @Value("${app.jwt.secret}")
    String encodedSecret;

    @Test
    void adminWriteRoutesRejectUsersAndAllowAdminTokensThroughAuthorization() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpResponse<String> userResponse = client.send(postProductRequest(token("ROLE_USER")),
                HttpResponse.BodyHandlers.ofString());
        HttpResponse<String> adminResponse = client.send(postProductRequest(token("ROLE_ADMIN")),
                HttpResponse.BodyHandlers.ofString());

        assertThat(userResponse.statusCode()).isEqualTo(403);
        assertSharedError(userResponse, 403, "FORBIDDEN", "/api/products");
        assertThat(adminResponse.statusCode()).isEqualTo(503); // Authorized; no product instance is registered in this isolated test.
        assertSharedError(adminResponse, 503, "SERVICE_UNAVAILABLE", "/api/products");
    }

    @Test
    void unauthenticatedRequestsUseTheSharedErrorShape() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpResponse<String> response = client.send(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/cart")).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(401);
        assertSharedError(response, 401, "UNAUTHORIZED", "/api/cart");
    }

    @Test
    void unreachableDownstreamReturnsServiceUnavailable() {
        assertThat(GatewayErrorWebExceptionHandler.statusFor(new NoRouteToHostException("No route to host")))
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    private HttpRequest postProductRequest(String token) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/products"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}"))
                .build();
    }

    private String token(String role) {
        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(encodedSecret));
        Instant now = Instant.now();
        return Jwts.builder()
                .subject("gateway-test@example.com")
                .claim("role", role)
                .claim("tokenType", "access")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(key)
                .compact();
    }

    private void assertSharedError(HttpResponse<String> response, int status, String code, String path) {
        assertThat(response.body()).contains("\"timestamp\"", "\"status\":" + status,
                "\"code\":\"" + code + "\"", "\"path\":\"" + path + "\"",
                "\"traceId\"", "\"fieldErrors\":[]");
    }
}
