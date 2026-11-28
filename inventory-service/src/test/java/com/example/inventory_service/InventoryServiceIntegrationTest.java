package com.example.inventory_service;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class InventoryServiceIntegrationTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
        properties.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
    }

    @Autowired MockMvc mockMvc;

    @Test
    @WithMockUser(roles = "ADMIN")
    void reserveCommitAndReleaseKeepAvailableStockConsistent() throws Exception {
        mockMvc.perform(put("/api/inventory/stock/55").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"onHand\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(5));
        String reservation = """
                {"orderId":900,"items":[{"productId":55,"quantity":2}]}
                """;
        mockMvc.perform(post("/api/inventory/reservations").contentType(MediaType.APPLICATION_JSON).content(reservation))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RESERVED"));
        mockMvc.perform(get("/api/inventory/stock/55"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(3));
        mockMvc.perform(post("/api/inventory/reservations/900/commit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMMITTED"));
        mockMvc.perform(post("/api/inventory/reservations/900/release"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"));
        mockMvc.perform(get("/api/inventory/stock/55"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onHand").value(5))
                .andExpect(jsonPath("$.reserved").value(0));
    }
}
