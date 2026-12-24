package com.example.order_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.ProductDetails;
import com.example.order_service.dto.OrderCreateRequest;
import com.example.order_service.dto.OrderItemRequest;
import com.example.order_service.dto.ShippingAddressRequest;
import com.example.order_service.entity.CustomerOrder;
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.service.OrderService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = {"spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false", "app.outbox.enabled=false"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class AdminOrderApiIntegrationTest {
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
    static class Mocks {
        @Bean @Primary ProductCatalogClient adminTestCatalogClient() { return mock(ProductCatalogClient.class); }
    }

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired MockMvc mvc;
    @Autowired OrderService orders;
    @Autowired OrderRepository repository;
    @Autowired JdbcTemplate jdbc;
    @Autowired ProductCatalogClient catalog;

    private static RequestPostProcessor admin() {
        return user("ops@rigforge.test").authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
    private static RequestPostProcessor buyer() {
        return user("buyer@rigforge.test").authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    @BeforeEach
    void catalogKnowsTwoProducts() {
        reset(catalog);
        when(catalog.findById(701L)).thenReturn(new ProductDetails(701L, "Ryzen 7 7800X3D", "CPU",
                new BigDecimal("34999.00"), 5, "AMD", "Processor (CPU)", "AMD", "https://img.example/cpu.png"));
        when(catalog.findById(702L)).thenReturn(new ProductDetails(702L, "Vengeance 32GB", "RAM",
                new BigDecimal("8999.00"), 5, "Corsair", "RAM", "Desktop DDR5", null));
    }

    private CustomerOrder place(String email, String name, String method, long productId, int qty) {
        return orders.create(email, name, new OrderCreateRequest(List.of(new OrderItemRequest(productId, qty)),
                method, null));
    }

    private void backdate(Long id, String isoInstant) {
        jdbc.update("UPDATE customer_orders SET created_at = ?::timestamptz WHERE id = ?", isoInstant, id);
    }

    @Test
    void filtersSearchSortAndStatusCounts() throws Exception {
        String tag = "list" + SEQ.incrementAndGet();
        CustomerOrder upi = place(tag + "-asha@example.com", "Asha Rao", "UPI", 701L, 1);
        CustomerOrder card = place(tag + "-ravi@example.com", "Ravi Kumar", "CARD", 702L, 2);
        CustomerOrder cod = place(tag + "-meera@example.com", "Meera Das", "CASH_ON_DELIVERY", 702L, 1);
        jdbc.update("UPDATE customer_orders SET status='CONFIRMED', payment_status='SUCCEEDED' WHERE id = ?", card.getId());
        jdbc.update("UPDATE customer_orders SET status='SHIPPED', payment_status='SUCCEEDED' WHERE id = ?", cod.getId());
        backdate(upi.getId(), "2026-01-10T18:40:00Z"); // 11 Jan 00:10 in Asia/Kolkata
        backdate(card.getId(), "2026-01-12T05:00:00Z");
        backdate(cod.getId(), "2026-01-13T05:00:00Z");

        mvc.perform(get("/api/admin/orders?q=" + tag + "&sort=created_asc").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].customerEmail",
                        contains(tag + "-asha@example.com", tag + "-ravi@example.com", tag + "-meera@example.com")))
                .andExpect(jsonPath("$.content[0].orderNumber").value("RF-%06d".formatted(upi.getId())))
                .andExpect(jsonPath("$.content[0].customerName").value("Asha Rao"))
                .andExpect(jsonPath("$.content[1].itemCount").value(2))
                .andExpect(jsonPath("$.content[1].paymentMethod").value("CARD"))
                .andExpect(jsonPath("$.content[1].paymentStatus").value("SUCCEEDED"))
                .andExpect(jsonPath("$.statusCounts.PENDING").value(1))
                .andExpect(jsonPath("$.statusCounts.CONFIRMED").value(1))
                .andExpect(jsonPath("$.statusCounts.SHIPPED").value(1))
                .andExpect(jsonPath("$.statusCounts.DELIVERED").value(0));

        // status filter narrows the rows but not the tab counts
        mvc.perform(get("/api/admin/orders?q=" + tag + "&status=confirmed").with(admin()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].customerEmail").value(tag + "-ravi@example.com"))
                .andExpect(jsonPath("$.statusCounts.PENDING").value(1));
        mvc.perform(get("/api/admin/orders?q=" + tag + "&paymentMethod=UPI").with(admin()))
                .andExpect(jsonPath("$.content", hasSize(1)));
        mvc.perform(get("/api/admin/orders?q=" + tag + "&paymentStatus=succeeded").with(admin()))
                .andExpect(jsonPath("$.totalElements").value(2));
        // sorting by total
        mvc.perform(get("/api/admin/orders?q=" + tag + "&sort=total_desc").with(admin()))
                .andExpect(jsonPath("$.content[0].customerEmail").value(tag + "-asha@example.com"));
        mvc.perform(get("/api/admin/orders?q=" + tag + "&sort=total_asc").with(admin()))
                .andExpect(jsonPath("$.content[0].customerEmail").value(tag + "-meera@example.com"));
        // date range is read in Asia/Kolkata and inclusive on both ends
        mvc.perform(get("/api/admin/orders?q=" + tag + "&from=2026-01-11&to=2026-01-11").with(admin()))
                .andExpect(jsonPath("$.content[0].customerEmail").value(tag + "-asha@example.com"))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/admin/orders?q=" + tag + "&to=2026-01-10").with(admin()))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/admin/orders?q=" + tag + "&from=2026-01-12").with(admin()))
                .andExpect(jsonPath("$.totalElements").value(2));
        // search by order number in each accepted spelling, and by name
        for (String number : new String[] {"RF-%06d".formatted(card.getId()), "rf" + card.getId(), "#" + card.getId()}) {
            mvc.perform(get("/api/admin/orders").param("q", number).with(admin()))
                    .andExpect(jsonPath("$.content[0].id").value(card.getId()));
        }
        mvc.perform(get("/api/admin/orders").param("q", "MEERA das").with(admin()))
                .andExpect(jsonPath("$.content[0].customerEmail").value(tag + "-meera@example.com"));
        // wildcard characters are literal
        mvc.perform(get("/api/admin/orders").param("q", "%").with(admin())).andExpect(jsonPath("$.totalElements").value(0));
        // paging
        mvc.perform(get("/api/admin/orders?q=" + tag + "&size=2&page=1&sort=created_asc").with(admin()))
                .andExpect(jsonPath("$.content", hasSize(1))).andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void invalidFiltersAreBadRequests() throws Exception {
        for (String bad : new String[] {"status=NOPE", "paymentMethod=BITCOIN", "sort=random", "size=0", "size=500",
                "page=-1", "from=2026-02-02&to=2026-01-01", "from=yesterday"}) {
            mvc.perform(get("/api/admin/orders?" + bad).with(admin())).andExpect(status().isBadRequest());
        }
    }

    @Test
    void onlyAdminsCanUseTheAdminOrderEndpoints() throws Exception {
        CustomerOrder order = place("perm" + SEQ.incrementAndGet() + "@example.com", "Perm", "CARD", 701L, 1);
        String[] urls = {"/api/admin/orders", "/api/admin/orders/" + order.getId()};
        for (String url : urls) {
            mvc.perform(get(url)).andExpect(status().isUnauthorized());
            mvc.perform(get(url).with(buyer())).andExpect(status().isForbidden());
        }
        mvc.perform(patch("/api/admin/orders/" + order.getId() + "/status").with(buyer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PACKED\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/orders/" + order.getId() + "/cancel").with(buyer())).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/orders/" + order.getId() + "/cancel")).andExpect(status().isUnauthorized());
    }

    @Test
    void detailComposesItemsTotalsShippingPaymentAndTimeline() throws Exception {
        var address = new ShippingAddressRequest("Asha Rao", "+91 98765 43210", "12 MG Road", "Indiranagar",
                "Bengaluru", "Karnataka", "560038", "in");
        CustomerOrder order = orders.create("detail@example.com", "Asha Rao", new OrderCreateRequest(
                List.of(new OrderItemRequest(701L, 1), new OrderItemRequest(702L, 2)), "UPI", address));
        // 702 can no longer be looked up: its stored name still shows and the page does not fail
        when(catalog.findById(702L)).thenThrow(new org.springframework.web.client.ResourceAccessException("timeout"));

        mvc.perform(get("/api/admin/orders/" + order.getId()).with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value("RF-%06d".formatted(order.getId())))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.customer.name").value("Asha Rao"))
                .andExpect(jsonPath("$.customer.email").value("detail@example.com"))
                .andExpect(jsonPath("$.shipping.recipientName").value("Asha Rao"))
                .andExpect(jsonPath("$.shipping.postalCode").value("560038"))
                .andExpect(jsonPath("$.shipping.country").value("IN"))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[?(@.productId==701)].brand").value("AMD"))
                .andExpect(jsonPath("$.items[?(@.productId==701)].subcategory").value("AMD"))
                .andExpect(jsonPath("$.items[?(@.productId==701)].imageUrl").value("https://img.example/cpu.png"))
                .andExpect(jsonPath("$.items[?(@.productId==702)].name").value("Vengeance 32GB"))
                .andExpect(jsonPath("$.items[?(@.productId==702)].brand").value(org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.nullValue())))
                .andExpect(jsonPath("$.items[?(@.productId==702)].lineTotal").value(17998.0))
                .andExpect(jsonPath("$.totals.subtotal").value(52997.0))
                .andExpect(jsonPath("$.totals.discount").value(0))
                .andExpect(jsonPath("$.totals.tax").value(0))
                .andExpect(jsonPath("$.totals.shipping").value(0))
                .andExpect(jsonPath("$.totals.grandTotal").value(52997.0))
                .andExpect(jsonPath("$.payment.available").value(false))
                .andExpect(jsonPath("$.payment.message").value("Payment information unavailable"))
                .andExpect(jsonPath("$.payment.method").value("UPI"))
                .andExpect(jsonPath("$.timeline", hasSize(1)))
                .andExpect(jsonPath("$.timeline[0].to").value("PENDING"))
                .andExpect(jsonPath("$.timeline[0].by").value("detail@example.com"))
                .andExpect(jsonPath("$.allowedTransitions", hasSize(0)))
                .andExpect(jsonPath("$.canCancel").value(true));

        mvc.perform(get("/api/admin/orders/999999999").with(admin())).andExpect(status().isNotFound());
    }

    @Test
    void paymentEventsAreDenormalisedOntoTheOrderAndStaleOnesAreIgnored() throws Exception {
        CustomerOrder order = place("pay@example.com", "Pay", "CARD", 701L, 1);
        Long id = order.getId();
        orders.paymentIntentCreated(id, 900L, order.getPaymentAttemptKey(), "pi_test_900", "secret", "NET_BANKING", "stub");
        mvc.perform(get("/api/admin/orders/" + id).with(admin()))
                .andExpect(jsonPath("$.payment.available").value(true))
                .andExpect(jsonPath("$.payment.method").value("NET_BANKING"))
                .andExpect(jsonPath("$.payment.provider").value("stub"))
                .andExpect(jsonPath("$.payment.reference").value("pi_test_900"))
                .andExpect(jsonPath("$.payment.paymentId").value(900))
                .andExpect(jsonPath("$.payment.status").value("REQUIRES_PAYMENT"));

        Instant paidAt = Instant.parse("2026-02-03T10:15:30Z");
        orders.paymentSucceeded(id, 900L, "NET_BANKING", paidAt);
        mvc.perform(get("/api/admin/orders/" + id).with(admin()))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.payment.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.payment.paidAt").exists())
                .andExpect(jsonPath("$.allowedTransitions[0]").value("PACKED"))
                .andExpect(jsonPath("$.timeline[1].to").value("CONFIRMED"))
                .andExpect(jsonPath("$.timeline[1].by").value("system"));
        assertThat(repository.findById(id).orElseThrow().getPaidAt()).isEqualTo(paidAt);

        // an event about some other (older) payment must not touch this order
        orders.paymentRefunded(id, 111L, new BigDecimal("1.00"), Instant.now());
        assertThat(repository.findById(id).orElseThrow().getRefundStatus()).isEqualTo("NONE");

        orders.paymentRefunded(id, 900L, new BigDecimal("34999.00"), Instant.parse("2026-02-04T09:00:00Z"));
        mvc.perform(get("/api/admin/orders/" + id).with(admin()))
                .andExpect(jsonPath("$.payment.status").value("REFUNDED"))
                .andExpect(jsonPath("$.payment.refundStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.payment.refundAmount").value(34999.0))
                .andExpect(jsonPath("$.payment.refundedAt").exists());
    }

    @Test
    void adminStatusChangesAreRecordedWithTheActorAndInvalidOnesAreRejected() throws Exception {
        CustomerOrder order = place("flow@example.com", "Flow", "CARD", 701L, 1);
        Long id = order.getId();
        orders.paymentIntentCreated(id, 910L, order.getPaymentAttemptKey(), "pi_test_910", "s", "CARD", "stub");
        orders.paymentSucceeded(id, 910L);

        mvc.perform(patch("/api/admin/orders/" + id + "/status").with(admin()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DELIVERED\"}")).andExpect(status().isConflict());
        mvc.perform(patch("/api/admin/orders/" + id + "/status").with(admin()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"PACKED\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PACKED"));
        mvc.perform(get("/api/admin/orders/" + id).with(admin()))
                .andExpect(jsonPath("$.timeline[-1:].to").value("PACKED"))
                .andExpect(jsonPath("$.timeline[-1:].by").value("ops@rigforge.test"))
                .andExpect(jsonPath("$.allowedTransitions[0]").value("SHIPPED"))
                .andExpect(jsonPath("$.canCancel").value(false));
        // a packed order can no longer be cancelled
        mvc.perform(post("/api/admin/orders/" + id + "/cancel").with(admin())).andExpect(status().isConflict());
    }

    @Test
    void customersSeeTheirOrderTimelineWithoutWhoChangedIt() throws Exception {
        CustomerOrder order = place("buyer@rigforge.test", "Buyer", "CARD", 701L, 1);
        Long id = order.getId();
        orders.paymentIntentCreated(id, 911L, order.getPaymentAttemptKey(), "pi_test_911", "s", "CARD", "stub");
        orders.paymentSucceeded(id, 911L);
        mvc.perform(patch("/api/admin/orders/" + id + "/status").with(admin()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"PACKED\"}")).andExpect(status().isOk());

        mvc.perform(get("/api/orders/" + id).with(buyer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timeline[*].status", contains("PENDING", "CONFIRMED", "PACKED")))
                .andExpect(jsonPath("$.timeline[1].note").value("Payment received"))
                .andExpect(jsonPath("$.timeline[2].at").exists())
                // the administrator's email stays internal
                .andExpect(jsonPath("$.timeline[2].by").doesNotExist())
                .andExpect(jsonPath("$.timeline[2].changedBy").doesNotExist());
        // lists stay light: no timeline per row
        mvc.perform(get("/api/orders").with(buyer()))
                .andExpect(jsonPath("$.content[0].timeline").doesNotExist());
    }

    @Test
    void adminCanCancelAPendingOrderAndItIsRecorded() throws Exception {
        CustomerOrder order = place("cancel@example.com", "Cancel", "CARD", 701L, 1);
        mvc.perform(post("/api/admin/orders/" + order.getId() + "/cancel").with(admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(get("/api/admin/orders/" + order.getId()).with(admin()))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.timeline[-1:].note").value("Cancelled by admin"))
                .andExpect(jsonPath("$.timeline[-1:].by").value("ops@rigforge.test"))
                .andExpect(jsonPath("$.canCancel").value(false));
        mvc.perform(post("/api/admin/orders/" + order.getId() + "/cancel").with(admin())).andExpect(status().isConflict());
        mvc.perform(post("/api/admin/orders/987654321/cancel").with(admin())).andExpect(status().isNotFound());
    }

    @Test
    void checkoutDetailsAreValidatedAndOptional() throws Exception {
        String items = "\"items\":[{\"productId\":701,\"quantity\":1}]";
        mvc.perform(post("/api/orders").with(buyer()).contentType(MediaType.APPLICATION_JSON)
                .content("{" + items + ",\"paymentMethod\":\"BITCOIN\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/orders").with(buyer()).contentType(MediaType.APPLICATION_JSON)
                .content("{" + items + ",\"shippingAddress\":{\"recipientName\":\"\"}}")).andExpect(status().isBadRequest());
        // an older client sending only items still works and is treated as a card order
        mvc.perform(post("/api/orders").with(buyer()).contentType(MediaType.APPLICATION_JSON).content("{" + items + "}"))
                .andExpect(status().isCreated());
        Long newest = jdbc.queryForObject("SELECT max(id) FROM customer_orders", Long.class);
        assertThat(repository.findById(newest).orElseThrow().getPaymentMethod().name()).isEqualTo("CARD");
    }
}
