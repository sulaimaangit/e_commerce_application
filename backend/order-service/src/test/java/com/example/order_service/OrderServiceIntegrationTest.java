package com.example.order_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.ProductDetails;
import com.example.order_service.outbox.OutboxEvent;
import com.example.order_service.outbox.OutboxEventRepository;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = {"spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false", "app.outbox.enabled=false"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class OrderServiceIntegrationTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
        properties.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
    }

    @TestConfiguration
    static class ClientMocks {
        @Bean(name = "mockProductCatalogClient") @Primary
        ProductCatalogClient productCatalogClient() { return mock(ProductCatalogClient.class); }
    }

    @Autowired MockMvc mockMvc;
    @Autowired ProductCatalogClient productCatalogClient;
    @Autowired OutboxEventRepository outboxEvents;

    @Test
    @WithMockUser(username = "buyer@example.com")
    void orderIsStoredWithCatalogPriceAndInventoryIsReserved() throws Exception {
        when(productCatalogClient.findById(77L)).thenReturn(new ProductDetails(77L, "Book", "Description",
                new BigDecimal("8.25"), 10, "Publisher", "Books", "Fiction", null));
        long outboxCount = outboxEvents.count();
        String request = """
                {"items":[{"productId":77,"quantity":2}]}
                """;
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.totalAmount").value(16.50))
                .andExpect(jsonPath("$.items[0].unitPrice").value(8.25));
        assertThat(outboxEvents.count()).isEqualTo(outboxCount + 1);
        OutboxEvent event = outboxEvents.findAll().stream()
                .max(java.util.Comparator.comparing(OutboxEvent::getId)).orElseThrow();
        assertThat(event.getTopic()).isEqualTo("ecommerce.order.events");
        assertThat(event.getEventType()).isEqualTo("OrderPlaced");
    }

    @Test
    @WithMockUser(username = "admin@example.com", roles = "ADMIN")
    void adminCanListOrders() throws Exception {
        when(productCatalogClient.findById(77L)).thenReturn(new ProductDetails(77L, "Book", "Description",
                new BigDecimal("8.25"), 10, "Publisher", "Books", "Fiction", null));
        String request = """
                {"items":[{"productId":77,"quantity":2}]}
                """;
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(16.50))
                .andExpect(jsonPath("$.items[0].productName").value("Book"));
        mockMvc.perform(get("/api/admin/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].totalAmount").value(16.50))
                .andExpect(jsonPath("$.content[0].itemCount").value(2))
                .andExpect(jsonPath("$.content[0].customerEmail").exists())
                .andExpect(jsonPath("$.statusCounts.PENDING").exists());
    }

    @Test
    void duplicateOrderRequestReplaysStoredResponseWithoutPublishingAgain() throws Exception {
        when(productCatalogClient.findById(77L)).thenReturn(new ProductDetails(77L, "Book", "Description",
                new BigDecimal("8.25"), 10, "Publisher", "Books", "Fiction", null));
        clearInvocations(productCatalogClient);
        long outboxCount = outboxEvents.count();
        UUID key = UUID.randomUUID();
        String request = """
                {"items":[{"productId":77,"quantity":2}]}
                """;

        MvcResult first = createOrder(key, request);
        MvcResult repeated = createOrder(key, request);

        assertThat(first.getResponse().getStatus()).isEqualTo(201);
        assertThat(repeated.getResponse().getStatus()).isEqualTo(201);
        assertThat(repeated.getResponse().getContentAsString())
                .isEqualTo(first.getResponse().getContentAsString());
        verify(productCatalogClient, times(1)).findById(77L);
        assertThat(outboxEvents.count()).isEqualTo(outboxCount + 1);
    }

    @Test
    void reusingOrderKeyForDifferentRequestReturns422() throws Exception {
        when(productCatalogClient.findById(77L)).thenReturn(new ProductDetails(77L, "Book", "Description",
                new BigDecimal("8.25"), 10, "Publisher", "Books", "Fiction", null));
        clearInvocations(productCatalogClient);
        UUID key = UUID.randomUUID();

        createOrder(key, "{\"items\":[{\"productId\":77,\"quantity\":2}]}");
        mockMvc.perform(post("/api/orders").with(user("buyer@example.com"))
                        .header("Idempotency-Key", key.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":77,\"quantity\":3}]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        verify(productCatalogClient, times(1)).findById(77L);
    }

    @Test
    void concurrentDuplicateOrderRequestReturnsRetryableConflict() throws Exception {
        CountDownLatch catalogEntered = new CountDownLatch(1);
        CountDownLatch allowCatalogResponse = new CountDownLatch(1);
        when(productCatalogClient.findById(77L)).thenAnswer(invocation -> {
            catalogEntered.countDown();
            if (!allowCatalogResponse.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to release order test");
            }
            return new ProductDetails(77L, "Book", "Description", new BigDecimal("8.25"), 10,
                    "Publisher", "Books", "Fiction", null);
        });
        UUID key = UUID.randomUUID();
        String request = "{\"items\":[{\"productId\":77,\"quantity\":2}]}";
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<MvcResult> first = executor.submit(() -> createOrder(key, request));
            assertThat(catalogEntered.await(5, TimeUnit.SECONDS)).isTrue();

            mockMvc.perform(post("/api/orders").with(user("buyer@example.com"))
                            .header("Idempotency-Key", key.toString())
                            .contentType(MediaType.APPLICATION_JSON).content(request))
                    .andExpect(status().isConflict())
                    .andExpect(header().string("Retry-After", "1"))
                    .andExpect(jsonPath("$.code").value("CONFLICT"));

            allowCatalogResponse.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS).getResponse().getStatus()).isEqualTo(201);
        } finally {
            allowCatalogResponse.countDown();
            executor.shutdownNow();
        }
    }

    // ------------------------------------------------------------------ email verification (JWT claim)

    private static final String ONE_ITEM = "{\"items\":[{\"productId\":77,\"quantity\":1}]}";

    private void stubBook() {
        when(productCatalogClient.findById(77L)).thenReturn(new ProductDetails(77L, "Book", "Description",
                new BigDecimal("8.25"), 10, "Publisher", "Books", "Fiction", null));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor tokenWith(Boolean emailVerified) {
        return jwt().authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_USER"))
                .jwt(token -> {
                    token.subject("buyer@example.com").claim("name", "Buyer").claim("userId", 5);
                    if (emailVerified != null) token.claim("emailVerified", emailVerified);
                });
    }

    @Test
    void anUnverifiedEmailCannotPlaceAnOrderEvenWithAValidSignedToken() throws Exception {
        stubBook();
        clearInvocations(productCatalogClient); // the mock is shared with the other tests
        long outboxBefore = outboxEvents.count();
        mockMvc.perform(post("/api/orders").with(tokenWith(false)).contentType(MediaType.APPLICATION_JSON).content(ONE_ITEM))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Verify your email")))
                .andExpect(jsonPath("$.traceId").exists())
                .andExpect(jsonPath("$.fieldErrors").isArray());
        // also with an Idempotency-Key, and nothing was created or published
        mockMvc.perform(post("/api/orders").with(tokenWith(false)).header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(ONE_ITEM))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
        assertThat(outboxEvents.count()).isEqualTo(outboxBefore);
        verify(productCatalogClient, times(0)).findById(any());
    }

    @Test
    void onlyATokenThatSaysTheEmailIsVerifiedCanOrder() throws Exception {
        stubBook();
        mockMvc.perform(post("/api/orders").with(tokenWith(true)).contentType(MediaType.APPLICATION_JSON).content(ONE_ITEM))
                .andExpect(status().isCreated());
        // no claim at all: auth-service always writes it, so its absence is not a yes
        mockMvc.perform(post("/api/orders").with(tokenWith(null)).contentType(MediaType.APPLICATION_JSON).content(ONE_ITEM))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
    }

    @Test
    void anUnverifiedUserCanStillUseTheCartAndReadTheirOrders() throws Exception {
        stubBook();
        mockMvc.perform(post("/api/cart/items").with(tokenWith(false)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":77,\"quantity\":1}"))
                .andExpect(status().is2xxSuccessful());
        mockMvc.perform(get("/api/cart").with(tokenWith(false))).andExpect(status().isOk());
        mockMvc.perform(get("/api/orders").with(tokenWith(false))).andExpect(status().isOk());
    }

    @Test
    void cartLinesCanBeResizedAndRemovedOneAtATime() throws Exception {
        stubBook();
        var owner = user("resize@example.com");
        mockMvc.perform(post("/api/cart/items").with(owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":77,\"quantity\":2}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalQuantity").value(2));
        mockMvc.perform(put("/api/cart/items/77").with(owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(5))
                .andExpect(jsonPath("$.totalQuantity").value(5));
        // out of range, and a product that is not in the cart
        mockMvc.perform(put("/api/cart/items/77").with(owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":0}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/cart/items/78").with(owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":1}"))
                .andExpect(status().isNotFound());
        // another user's cart is untouched by this one's edits
        mockMvc.perform(put("/api/cart/items/77").with(user("someone-else@example.com"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/cart/items/77").with(owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalQuantity").value(0));
        // removing again is a harmless no-op
        mockMvc.perform(delete("/api/cart/items/77").with(owner)).andExpect(status().isOk());
    }

    private MvcResult createOrder(UUID key, String request) throws Exception {
        return mockMvc.perform(post("/api/orders").with(user("buyer@example.com"))
                        .header("Idempotency-Key", key.toString())
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andReturn();
    }
}
