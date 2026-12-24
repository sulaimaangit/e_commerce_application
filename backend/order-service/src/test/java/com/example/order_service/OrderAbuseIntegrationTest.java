package com.example.order_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.ProductDetails;
import com.example.order_service.entity.CustomerOrder;
import com.example.order_service.entity.OrderStatus;
import com.example.order_service.payment.entity.Payment;
import com.example.order_service.payment.entity.PaymentStatus;
import com.example.order_service.payment.repository.PaymentRepository;
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.service.OrderService;
import java.math.BigDecimal;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What a hostile but signed-in customer could do with orders and carts. */
@SpringBootTest(properties = {"spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false", "app.outbox.enabled=false", "app.orders.max-open-unpaid=3"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class OrderAbuseIntegrationTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
        properties.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
    }

    @TestConfiguration
    static class Mocks {
        @Bean(name = "mockProductCatalogClient") @Primary
        ProductCatalogClient productCatalogClient() { return mock(ProductCatalogClient.class); }
    }

    @Autowired MockMvc mvc;
    @Autowired ProductCatalogClient catalog;
    @Autowired OrderRepository orders;
    @Autowired OrderService orderService;
    @Autowired PaymentRepository payments;

    @BeforeEach
    void everyProductExists() {
        when(catalog.findById(anyLong())).thenAnswer(call -> new ProductDetails(call.getArgument(0), "Part", "Description",
                new BigDecimal("100.00"), 10, "Brand", "Parts", "Any", null));
    }

    private ResultActions send(String path, String owner, String body) throws Exception {
        return mvc.perform(post(path).with(user(owner)).contentType("application/json").content(body));
    }

    private static String order(String... lines) {
        return "{\"items\":[" + String.join(",", lines) + "]}";
    }

    private static String line(long product, int quantity) {
        return "{\"productId\":" + product + ",\"quantity\":" + quantity + "}";
    }

    private static String differentProducts(int count) {
        return order(LongStream.rangeClosed(1, count).mapToObj(id -> line(id, 1)).toArray(String[]::new));
    }

    @Test
    void ordersCannotBeMadeHuge() throws Exception {
        send("/api/orders", "big@example.com", differentProducts(51)).andExpect(status().isBadRequest());
        send("/api/orders", "big@example.com", order(line(1, 101))).andExpect(status().isBadRequest());
        send("/api/orders", "big@example.com", order(line(1, 60), line(1, 60))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("at most 100")));
        send("/api/orders", "big@example.com", order(line(1, -5))).andExpect(status().isBadRequest());
        send("/api/orders", "big@example.com", differentProducts(50)).andExpect(status().isCreated());
    }

    @Test
    void oneCustomerCannotReserveStockWithEndlessUnpaidOrders() throws Exception {
        String hoarder = "hoarder@example.com";
        for (int i = 0; i < 3; i++) send("/api/orders", hoarder, order(line(1, 1))).andExpect(status().isCreated());
        send("/api/orders", hoarder, order(line(1, 1))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT")).andExpect(jsonPath("$.message").value(containsString("unpaid")));
        send("/api/orders", "someone.else@example.com", order(line(1, 1))).andExpect(status().isCreated());

        // cancelling one makes room again
        Long first = orders.findAll().stream().filter(o -> o.getOwnerEmail().equals(hoarder)).findFirst().orElseThrow().getId();
        send("/api/orders/" + first + "/cancel", hoarder, "").andExpect(status().isOk());
        send("/api/orders", hoarder, order(line(1, 1))).andExpect(status().isCreated());
    }

    @Test
    void theCartHasTheSameLimits() throws Exception {
        String owner = "cart@example.com";
        send("/api/cart/items", owner, line(1, 60)).andExpect(status().isOk());
        send("/api/cart/items", owner, line(1, 60)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("at most 100")));
        for (long product = 2; product <= 50; product++) send("/api/cart/items", owner, line(product, 1)).andExpect(status().isOk());
        send("/api/cart/items", owner, line(51, 1)).andExpect(status().isBadRequest());
        send("/api/cart/items", owner, line(50, 1)).andExpect(status().isOk());
    }

    @Test
    void someoneElsesOrderCannotBeReadEditedOrCancelled() throws Exception {
        send("/api/orders", "owner@example.com", order(line(1, 1))).andExpect(status().isCreated());
        Long id = orders.findAll().stream().filter(o -> o.getOwnerEmail().equals("owner@example.com")).findFirst().orElseThrow().getId();
        mvc.perform(get("/api/orders/" + id).with(user("thief@example.com"))).andExpect(status().isNotFound());
        send("/api/orders/" + id + "/cancel", "thief@example.com", "").andExpect(status().isNotFound());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/orders/" + id)
                .with(user("thief@example.com")).contentType("application/json").content(order(line(1, 2)))).andExpect(status().isNotFound());
    }

    @Test
    void anEditCannotOverwriteAPaymentThatArrivedMeanwhile() throws Exception {
        send("/api/orders", "racer@example.com", order(line(1, 1))).andExpect(status().isCreated());
        CustomerOrder paid = orders.findAll().stream().filter(o -> o.getOwnerEmail().equals("racer@example.com")).findFirst().orElseThrow();
        paid.setPaymentRecordId(900L);
        orders.saveAndFlush(paid);

        CustomerOrder readBeforePayment = orders.findWithItemsById(paid.getId()).orElseThrow();
        orderService.paymentSucceeded(paid.getId(), 900L);
        readBeforePayment.setTotalAmount(new BigDecimal("99999.00"));
        assertThatThrownBy(() -> orders.saveAndFlush(readBeforePayment)).isInstanceOf(OptimisticLockingFailureException.class);

        CustomerOrder now = orders.findById(paid.getId()).orElseThrow();
        assertThat(now.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(now.getTotalAmount()).isEqualByComparingTo("100.00");
    }

    @Test
    void paidAndCancelledCannotOverwriteEachOther() {
        Payment payment = new Payment();
        payment.setOrderId(5000L);
        payment.setOwnerEmail("racer@example.com");
        payment.setAmount(new BigDecimal("100.00"));
        payment.setCurrency("INR");
        payment.setStatus(PaymentStatus.REQUIRES_PAYMENT);
        payment.setIdempotencyKey("race");
        payment.setGatewayIntentId("pi_race");
        Long id = payments.saveAndFlush(payment).getId();

        Payment cancelling = payments.findById(id).orElseThrow();
        Payment succeeding = payments.findById(id).orElseThrow();
        succeeding.setStatus(PaymentStatus.SUCCEEDED);
        payments.saveAndFlush(succeeding);
        cancelling.setStatus(PaymentStatus.CANCELED);
        assertThatThrownBy(() -> payments.saveAndFlush(cancelling)).isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(payments.findById(id).orElseThrow().getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void sqlInTheAdminSearchIsOnlyEverData() throws Exception {
        send("/api/orders", "search@example.com", order(line(1, 1))).andExpect(status().isCreated());
        long before = orders.count();
        for (String attack : new String[] {"' OR 1=1 --", "%' OR '1'='1", "'; DROP TABLE customer_orders; --"}) {
            mvc.perform(get("/api/admin/orders").param("q", attack).with(user("admin@example.com").roles("ADMIN")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        }
        assertThat(orders.count()).isEqualTo(before);
    }
}
