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

// Every route points at a closed local port, so an authorised request reaches the routing layer and fails
// there with 503 instead of hitting a service that may happen to run on this machine.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "AUTH_SERVICE_URL=http://127.0.0.1:9", "CATALOG_SERVICE_URL=http://127.0.0.1:9",
        "ORDER_SERVICE_URL=http://127.0.0.1:9"})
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
        assertThat(adminResponse.statusCode()).isEqualTo(503); // Authorized; the catalog route target is unreachable in this test.
        assertSharedError(adminResponse, 503, "SERVICE_UNAVAILABLE", "/api/products");
    }

    @Test
    void brandAndSubcategoryWritesAreAdminOnlyWhileReadsArePublic() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        String[][] writes = {{"POST", "/api/brands"}, {"PUT", "/api/brands/1"}, {"PATCH", "/api/brands/1/deactivate"},
                {"POST", "/api/categories/1/subcategories"}, {"PUT", "/api/subcategories/1"},
                {"PATCH", "/api/subcategories/1/deactivate"}, {"PATCH", "/api/categories/1/deactivate"}};
        for (String[] write : writes) {
            assertThat(send(client, write[0], write[1], null).statusCode()).as("anonymous " + write[1]).isEqualTo(401);
            assertThat(send(client, write[0], write[1], token("ROLE_USER")).statusCode())
                    .as("user " + write[0] + " " + write[1]).isEqualTo(403);
            // authorised, but the catalog route target is unreachable in this test
            assertThat(send(client, write[0], write[1], token("ROLE_ADMIN")).statusCode())
                    .as("admin " + write[0] + " " + write[1]).isEqualTo(503);
        }
        for (String read : new String[] {"/api/brands", "/api/categories/1/subcategories", "/api/products/facets"}) {
            assertThat(send(client, "GET", read, null).statusCode()).as("public " + read).isEqualTo(503);
        }
    }

    @Test
    void adminInventoryRoutesAreAdminOnly() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        String[][] calls = {{"GET", "/api/admin/inventory"}, {"GET", "/api/admin/inventory/export"},
                {"GET", "/api/admin/inventory/7"}, {"POST", "/api/admin/inventory/7/adjustments"},
                {"PATCH", "/api/admin/inventory/7/threshold"}, {"GET", "/api/admin/orders/5"},
                {"POST", "/api/admin/orders/5/cancel"}};
        for (String[] call : calls) {
            assertThat(send(client, call[0], call[1], null).statusCode()).as("anonymous " + call[1]).isEqualTo(401);
            assertThat(send(client, call[0], call[1], token("ROLE_USER")).statusCode())
                    .as("user " + call[0] + " " + call[1]).isEqualTo(403);
            // authorised and routed, but the route targets are unreachable in this test
            assertThat(send(client, call[0], call[1], token("ROLE_ADMIN")).statusCode())
                    .as("admin " + call[0] + " " + call[1]).isEqualTo(503);
        }
    }

    private HttpResponse<String> send(HttpClient client, String method, String path, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, method.equals("GET") ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString("{}"));
        if (token != null) request.header("Authorization", "Bearer " + token);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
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
