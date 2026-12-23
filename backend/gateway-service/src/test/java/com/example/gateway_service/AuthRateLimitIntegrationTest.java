package com.example.gateway_service;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        // route targets are a closed port: nothing reaches a service that may be running on this machine
        properties = {"AUTH_SERVICE_URL=http://127.0.0.1:9", "CATALOG_SERVICE_URL=http://127.0.0.1:9",
                "ORDER_SERVICE_URL=http://127.0.0.1:9", "app.rate-limit.strict-max=3", "app.rate-limit.session-max=5",
                "app.rate-limit.mail-max=2", "app.rate-limit.window-seconds=60"})
class AuthRateLimitIntegrationTest {
    @LocalServerPort int port;

    private HttpResponse<String> send(String method, String path, String clientIp) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json").header("X-Forwarded-For", clientIp)
                .method(method, method.equals("GET") ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString("{}"));
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void signInEndpointsAreLimitedPerClientWithTheSharedErrorShape() throws Exception {
        for (String path : new String[] {"/api/auth/login", "/api/auth/google"}) { // login and Google share a group
            // a different client is never affected
            assertThat(send("POST", "/api/auth/register", "10.0.0.9").statusCode()).isNotEqualTo(429);
        }
        String ip = "203.0.113.7";
        for (int attempt = 1; attempt <= 3; attempt++) {
            assertThat(send("POST", attempt % 2 == 0 ? "/api/auth/google" : "/api/auth/login", ip).statusCode())
                    .as("attempt " + attempt).isNotEqualTo(429); // routed on (to an unreachable auth-service here)
        }
        HttpResponse<String> limited = send("POST", "/api/auth/google", ip);
        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.headers().firstValue("Retry-After")).isPresent();
        assertThat(limited.body()).contains("\"status\":429", "\"code\":\"RATE_LIMITED\"",
                "\"path\":\"/api/auth/google\"", "\"traceId\"", "\"fieldErrors\":[]");
        assertThat(send("POST", "/api/auth/login", "198.51.100.4").statusCode()).isNotEqualTo(429);
    }

    @Test
    void accountSecretEndpointsAreLimitedBeforeAuthenticationAndIndependentlyOfSignIn() throws Exception {
        String ip = "203.0.113.50";
        for (int attempt = 1; attempt <= 3; attempt++) {
            assertThat(send("POST", "/api/users/me/password", ip).statusCode()).isNotEqualTo(429);
        }
        assertThat(send("POST", "/api/users/me/password", ip).statusCode()).isEqualTo(429);
        assertThat(send("POST", "/api/users/me/email", ip).statusCode()).isEqualTo(429); // same group
        assertThat(send("DELETE", "/api/users/me", ip).statusCode()).isEqualTo(429);
        assertThat(send("POST", "/api/auth/login", ip).statusCode()).isNotEqualTo(429);   // sign-in group untouched
    }

    @Test
    void ordinaryReadsAndOtherPostsAreNeverLimited() throws Exception {
        String ip = "203.0.113.99";
        for (int i = 0; i < 12; i++) {
            assertThat(send("GET", "/api/users/me", ip).statusCode()).isNotEqualTo(429);
            assertThat(send("GET", "/api/products", ip).statusCode()).isNotEqualTo(429);
            assertThat(send("POST", "/api/orders", ip).statusCode()).isNotEqualTo(429);
        }
    }

    @Test
    void tokenRefreshHasItsOwnMoreGenerousLimit() throws Exception {
        String ip = "203.0.113.120";
        for (int i = 1; i <= 5; i++) {
            assertThat(send("POST", "/api/auth/refresh", ip).statusCode()).as("refresh " + i).isNotEqualTo(429);
        }
        assertThat(send("POST", "/api/auth/refresh", ip).statusCode()).isEqualTo(429);
        assertThat(send("POST", "/api/auth/login", ip).statusCode()).isNotEqualTo(429);
    }

    @Test
    void endpointsThatSendMailShareTheStrictestLimitSoNobodyCanBeMailBombed() throws Exception {
        String ip = "203.0.113.200";
        assertThat(send("POST", "/api/auth/forgot-password", ip).statusCode()).isNotEqualTo(429);
        assertThat(send("POST", "/api/auth/resend-verification", ip).statusCode()).isNotEqualTo(429); // same group
        HttpResponse<String> limited = send("POST", "/api/auth/forgot-password", ip);
        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.headers().firstValue("Retry-After")).isPresent();
        assertThat(limited.body()).contains("\"code\":\"RATE_LIMITED\"", "\"path\":\"/api/auth/forgot-password\"");
        assertThat(send("POST", "/api/auth/resend-verification", ip).statusCode()).isEqualTo(429);
        // other clients and other groups are unaffected
        assertThat(send("POST", "/api/auth/forgot-password", "198.51.100.77").statusCode()).isNotEqualTo(429);
        assertThat(send("POST", "/api/auth/login", ip).statusCode()).isNotEqualTo(429);
    }

    @Test
    void redeemingEmailedLinksSharesTheSignInLimit() throws Exception {
        String ip = "203.0.113.210";
        String[] paths = {"/api/auth/verify-email", "/api/auth/reset-password", "/api/auth/confirm-email-change"};
        for (int attempt = 0; attempt < 3; attempt++) {
            assertThat(send("POST", paths[attempt], ip).statusCode()).as(paths[attempt]).isNotEqualTo(429);
        }
        assertThat(send("POST", "/api/auth/reset-password", ip).statusCode()).isEqualTo(429);
        assertThat(send("POST", "/api/auth/login", ip).statusCode()).isEqualTo(429);
    }
}
