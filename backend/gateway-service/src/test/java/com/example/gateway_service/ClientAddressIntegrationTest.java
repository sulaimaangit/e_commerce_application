package com.example.gateway_service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** A client must not be able to pick the address it is rate-limited by. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.rate-limit.strict-max=3", "app.rate-limit.order-max=2", "app.rate-limit.window-seconds=60"})
class ClientAddressIntegrationTest {
    private static final List<String> SEEN_BY_AUTH_SERVICE = new CopyOnWriteArrayList<>();
    private static final HttpServer AUTH_SERVICE = startAuthService();

    @LocalServerPort int port;

    private static HttpServer startAuthService() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                SEEN_BY_AUTH_SERVICE.add(String.join("|", exchange.getRequestHeaders().get(ClientAddressFilter.HEADER)));
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @DynamicPropertySource
    static void routes(DynamicPropertyRegistry registry) {
        registry.add("AUTH_SERVICE_URL", () -> "http://127.0.0.1:" + AUTH_SERVICE.getAddress().getPort());
        registry.add("CATALOG_SERVICE_URL", () -> "http://127.0.0.1:9");
        registry.add("ORDER_SERVICE_URL", () -> "http://127.0.0.1:9");
    }

    @AfterAll
    static void stop() {
        AUTH_SERVICE.stop(0);
    }

    private int send(String method, String path, String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString("{}"));
        if (headers.length > 0) request.headers(headers);
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    @Test
    void inventedForwardedForEntriesDoNotEscapeTheLimit() throws Exception {
        // the proxy in front appends the real address last; everything before it came from the client
        for (int attempt = 1; attempt <= 3; attempt++) {
            assertThat(send("POST", "/api/auth/login", "X-Forwarded-For", "9.9.9." + attempt + ", 203.0.113.40"))
                    .as("attempt " + attempt).isEqualTo(204);
        }
        assertThat(send("POST", "/api/auth/login", "X-Forwarded-For", "9.9.9.200, 203.0.113.40")).isEqualTo(429);
        assertThat(send("POST", "/api/auth/login", "X-Client-Ip", "1.2.3.4", "X-Forwarded-For", "203.0.113.40"))
                .as("the internal header is not accepted from outside either").isEqualTo(429);
    }

    @Test
    void theServicesReceiveTheResolvedAddressAndNeverTheClientsOwnClaim() throws Exception {
        SEEN_BY_AUTH_SERVICE.clear();
        send("POST", "/api/auth/register", "X-Client-Ip", "1.2.3.4", "X-Forwarded-For", "6.6.6.6, 198.51.100.20");
        assertThat(SEEN_BY_AUTH_SERVICE).containsExactly("198.51.100.20");

        SEEN_BY_AUTH_SERVICE.clear();
        send("POST", "/api/auth/register", "X-Client-Ip", "1.2.3.4", "X-Forwarded-For", "<script>");
        assertThat(SEEN_BY_AUTH_SERVICE).as("not an address: the socket's is used").hasSize(1)
                .allMatch(address -> address.equals("127.0.0.1") || address.startsWith("0:0:0:0:0:0:0:1"));
    }

    @Test
    void addressesInOneIpv6NetworkShareALimit() throws Exception {
        for (int attempt = 1; attempt <= 3; attempt++) {
            assertThat(send("POST", "/api/auth/login", "X-Forwarded-For", "2001:db8:1:2::" + attempt)).isEqualTo(204);
        }
        assertThat(send("POST", "/api/auth/login", "X-Forwarded-For", "2001:db8:1:2:aaaa::1")).isEqualTo(429);
        assertThat(send("POST", "/api/auth/login", "X-Forwarded-For", "2001:db8:1:3::1")).isEqualTo(204);
    }

    @Test
    void placingAndEditingOrdersIsLimitedBecauseEveryOrderReservesStock() throws Exception {
        String[] client = {"X-Forwarded-For", "203.0.113.60"};
        assertThat(send("POST", "/api/orders", client)).isEqualTo(401);
        assertThat(send("PUT", "/api/orders/7", client)).isEqualTo(401);
        assertThat(send("POST", "/api/orders", client)).isEqualTo(429);
        assertThat(send("POST", "/api/orders/7/cancel", client)).as("cancelling is never blocked").isEqualTo(401);
    }
}
