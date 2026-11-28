package com.example.order_service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.order_service.client.InventoryClient;
import com.example.order_service.client.InventoryOperationResponse;
import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.ProductDetails;
import com.example.order_service.client.PaymentClient;
import com.example.order_service.client.PaymentIntentResponse;
import java.math.BigDecimal;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.mockito.Mockito.mock;

@SpringBootTest(properties = "eureka.client.enabled=false")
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
        @Bean @Primary ProductCatalogClient productCatalogClient() { return mock(ProductCatalogClient.class); }
        @Bean @Primary InventoryClient inventoryClient() { return mock(InventoryClient.class); }
        @Bean @Primary PaymentClient paymentClient() { return mock(PaymentClient.class); }
    }

    @Autowired MockMvc mockMvc;
    @Autowired ProductCatalogClient productCatalogClient;
    @Autowired InventoryClient inventoryClient;
    @Autowired PaymentClient paymentClient;

    @Test
    @WithMockUser(username = "buyer@example.com")
    void orderIsStoredWithCatalogPriceAndInventoryIsReserved() throws Exception {
        when(productCatalogClient.findById(77L)).thenReturn(new ProductDetails(77L, "Book", "Description",
                new BigDecimal("8.25"), 10, "Publisher", "Books", "Fiction", null));
        when(inventoryClient.reserve(any())).thenReturn(new InventoryOperationResponse(1L, "RESERVED"));
        when(paymentClient.createIntent(any())).thenReturn(new PaymentIntentResponse(5L, 1L,
                "REQUIRES_PAYMENT", "pi_test_1", "secret_1"));
        String request = """
                {"items":[{"productId":77,"quantity":2}]}
                """;
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.totalAmount").value(16.50))
                .andExpect(jsonPath("$.items[0].unitPrice").value(8.25));
    }
}
