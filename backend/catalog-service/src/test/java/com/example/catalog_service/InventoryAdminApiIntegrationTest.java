package com.example.catalog_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.catalog_service.service.CatalogService;
import com.example.ecommerce.events.SagaEvents;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false", "app.outbox.enabled=false"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class InventoryAdminApiIntegrationTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
        properties.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
    }

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CatalogService catalog;
    @Autowired JdbcTemplate jdbc;

    private static RequestPostProcessor admin() {
        return user("ops@rigforge.test").authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
    private static RequestPostProcessor buyer() {
        return user("buyer@rigforge.test").authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, RequestPostProcessor who, String body) throws Exception {
        if (who != null) request = request.with(who);
        if (body != null) request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(request);
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private long categoryId(String name) throws Exception {
        for (JsonNode c : body(send(get("/api/categories"), null, null))) if (c.get("name").asText().equals(name)) return c.get("id").asLong();
        throw new AssertionError(name);
    }
    private long subcategoryId(long category, String name) throws Exception {
        for (JsonNode s : body(send(get("/api/categories/" + category + "/subcategories"), null, null)))
            if (s.get("name").asText().equals(name)) return s.get("id").asLong();
        throw new AssertionError(name);
    }
    private long brandId(String name) throws Exception {
        for (JsonNode b : body(send(get("/api/brands"), null, null))) if (b.get("name").asText().equals(name)) return b.get("id").asLong();
        throw new AssertionError(name);
    }

    private long product(String name, int stock, long brand, long category, Long subcategory) throws Exception {
        return body(send(post("/api/products"), admin(), """
                {"name":"%s","price":100,"stockQuantity":%d,"brandId":%d,"categoryId":%d,"subcategoryId":%s}
                """.formatted(name, stock, brand, category, subcategory)).andExpect(status().isCreated())).get("id").asLong();
    }

    private long versionOf(long productId) throws Exception {
        return body(send(get("/api/admin/inventory/" + productId), admin(), null)).get("stock").get("version").asLong();
    }

    private ResultActions adjust(long productId, String type, int quantity, String reason, long version) throws Exception {
        return send(post("/api/admin/inventory/" + productId + "/adjustments"), admin(), """
                {"type":"%s","quantity":%d,"reason":"%s","note":"n","expectedVersion":%d}
                """.formatted(type, quantity, reason, version));
    }

    @Test
    void onlyAdminsCanReadOrChangeInventory() throws Exception {
        long id = product("Perm " + SEQ.incrementAndGet(), 5, brandId("Corsair"), categoryId("RAM"), null);
        String adj = "{\"type\":\"RESTOCK\",\"quantity\":1,\"reason\":\"x\",\"expectedVersion\":0}";
        String[][] calls = {{"GET", "/api/admin/inventory"}, {"GET", "/api/admin/inventory/export"},
                {"GET", "/api/admin/inventory/" + id}, {"POST", "/api/admin/inventory/" + id + "/adjustments"},
                {"PATCH", "/api/admin/inventory/" + id + "/threshold"}};
        for (String[] call : calls) {
            var request = switch (call[0]) {
                case "GET" -> get(call[1]);
                case "POST" -> post(call[1]);
                default -> patch(call[1]);
            };
            send(request, null, adj).andExpect(status().isUnauthorized());
            send(request, buyer(), adj).andExpect(status().isForbidden());
        }
        // ...and the buyer-facing stock lookup still works for ordinary signed-in users
        send(get("/api/inventory/stock/" + id), buyer(), null).andExpect(status().isOk());
    }

    @Test
    void listSearchFiltersSortPagingAndSummary() throws Exception {
        String tag = "Lst" + SEQ.incrementAndGet();
        long ram = categoryId("RAM"), storage = categoryId("Storage");
        long ddr5 = subcategoryId(ram, "Desktop DDR5"), ddr4 = subcategoryId(ram, "Desktop DDR4");
        long corsair = brandId("Corsair"), kingston = brandId("Kingston");
        long a = product(tag + " Alpha DDR5", 20, corsair, ram, ddr5);
        long b = product(tag + " Beta DDR4", 3, corsair, ram, ddr4);
        long c = product(tag + "_Gamma SSD", 0, kingston, storage, null);
        long d = product(tag + " Delta", 5, kingston, ram, ddr5);
        send(patch("/api/admin/inventory/" + d + "/threshold"), admin(), "{\"lowStockThreshold\":2}").andExpect(status().isOk());

        // row content: SKU, on hand, reserved, available, threshold, status
        send(get("/api/admin/inventory?q=" + tag + "&sort=name_asc"), admin(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[*].name", contains(tag + " Alpha DDR5", tag + " Beta DDR4",
                        tag + " Delta", tag + "_Gamma SSD")))
                .andExpect(jsonPath("$.content[0].sku").value("RF-%06d".formatted(a)))
                .andExpect(jsonPath("$.content[0].onHand").value(20))
                .andExpect(jsonPath("$.content[0].reserved").value(0))
                .andExpect(jsonPath("$.content[0].available").value(20))
                .andExpect(jsonPath("$.content[0].lowStockThreshold").value(5))
                .andExpect(jsonPath("$.content[0].status").value("IN_STOCK"))
                .andExpect(jsonPath("$.content[0].brand").value("Corsair"))
                .andExpect(jsonPath("$.content[0].category").value("RAM"))
                .andExpect(jsonPath("$.content[0].subcategory").value("Desktop DDR5"))
                .andExpect(jsonPath("$.content[1].status").value("LOW_STOCK"))
                .andExpect(jsonPath("$.content[2].status").value("IN_STOCK")) // 5 vs threshold 2
                .andExpect(jsonPath("$.content[3].status").value("OUT_OF_STOCK"))
                .andExpect(jsonPath("$.content[3].subcategory").doesNotExist());
        // search: name partial and case-insensitive, SKU, and literal wildcards
        send(get("/api/admin/inventory?q=" + tag.toLowerCase() + " alp"), admin(), null).andExpect(jsonPath("$.totalElements").value(1));
        send(get("/api/admin/inventory").param("q", "rf-%06d".formatted(c)), admin(), null)
                .andExpect(jsonPath("$.content[0].name").value(tag + "_Gamma SSD"));
        send(get("/api/admin/inventory").param("q", tag + "_"), admin(), null).andExpect(jsonPath("$.totalElements").value(1));
        send(get("/api/admin/inventory").param("q", "%"), admin(), null).andExpect(jsonPath("$.totalElements").value(0));
        // filters
        send(get("/api/admin/inventory?q=" + tag + "&brandId=" + kingston), admin(), null).andExpect(jsonPath("$.totalElements").value(2));
        send(get("/api/admin/inventory?q=" + tag + "&categoryId=" + ram), admin(), null).andExpect(jsonPath("$.totalElements").value(3));
        send(get("/api/admin/inventory?q=" + tag + "&categoryId=" + ram + "&subcategoryId=" + ddr5), admin(), null)
                .andExpect(jsonPath("$.totalElements").value(2));
        send(get("/api/admin/inventory?q=" + tag + "&status=LOW_STOCK"), admin(), null)
                .andExpect(jsonPath("$.content[*].name", contains(tag + " Beta DDR4")));
        send(get("/api/admin/inventory?q=" + tag + "&status=out_of_stock"), admin(), null)
                .andExpect(jsonPath("$.content[*].name", contains(tag + "_Gamma SSD")));
        send(get("/api/admin/inventory?q=" + tag + "&status=IN_STOCK"), admin(), null).andExpect(jsonPath("$.totalElements").value(2));
        // sorting and paging
        send(get("/api/admin/inventory?q=" + tag + "&sort=available_desc"), admin(), null)
                .andExpect(jsonPath("$.content[0].name").value(tag + " Alpha DDR5"));
        send(get("/api/admin/inventory?q=" + tag + "&sort=available_asc"), admin(), null)
                .andExpect(jsonPath("$.content[0].name").value(tag + "_Gamma SSD"));
        send(get("/api/admin/inventory?q=" + tag + "&sort=name_desc&size=3&page=1"), admin(), null)
                .andExpect(jsonPath("$.content", hasSize(1))).andExpect(jsonPath("$.totalPages").value(2));
        adjust(b, "RESTOCK", 1, "touch", versionOf(b)).andExpect(status().isCreated());
        send(get("/api/admin/inventory?q=" + tag + "&sort=updated_desc"), admin(), null)
                .andExpect(jsonPath("$.content[0].name").value(tag + " Beta DDR4"));
        // summary counts every live product, not just the filtered rows
        var all = body(send(get("/api/admin/inventory?q=" + tag), admin(), null)).get("summary");
        assertThat(all.get("totalProducts").asLong()).isGreaterThanOrEqualTo(4);
        assertThat(all.get("outOfStock").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(all.get("lowStock").asLong()).isGreaterThanOrEqualTo(1);
        // bad input
        for (String bad : new String[] {"status=nope", "sort=random", "size=0", "size=101", "page=-1", "categoryId=abc"}) {
            send(get("/api/admin/inventory?" + bad), admin(), null).andExpect(status().isBadRequest());
        }
        // a deleted product leaves the list
        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/products/" + d), admin(), null)
                .andExpect(status().isNoContent());
        send(get("/api/admin/inventory?q=" + tag), admin(), null).andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void restockAdjustAndWriteOffWithHistoryAndReasonRules() throws Exception {
        long id = product("Hist " + SEQ.incrementAndGet(), 10, brandId("Corsair"), categoryId("RAM"), null);

        adjust(id, "RESTOCK", 5, "Supplier delivery", versionOf(id)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.stock.onHand").value(15)).andExpect(jsonPath("$.stock.available").value(15));
        adjust(id, "WRITE_OFF", 2, "Damaged in transit", versionOf(id)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.stock.onHand").value(13));
        adjust(id, "ADJUSTMENT", 20, "Recount", versionOf(id)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.stock.onHand").value(20));

        // newest first, with deltas, resulting on-hand, reason and the admin's identity
        send(get("/api/admin/inventory/" + id), admin(), null)
                .andExpect(jsonPath("$.movementsTotal").value(4))
                .andExpect(jsonPath("$.movements[*].type", contains("ADJUSTMENT", "WRITE_OFF", "RESTOCK", "INITIAL")))
                .andExpect(jsonPath("$.movements[0].onHandDelta").value(7))
                .andExpect(jsonPath("$.movements[0].onHandAfter").value(20))
                .andExpect(jsonPath("$.movements[0].reason").value("Recount"))
                .andExpect(jsonPath("$.movements[0].actor").value("ops@rigforge.test"))
                .andExpect(jsonPath("$.movements[0].at").exists())
                .andExpect(jsonPath("$.movements[1].onHandDelta").value(-2))
                .andExpect(jsonPath("$.movements[1].reason").value("Damaged in transit"))
                .andExpect(jsonPath("$.movements[3].actor").value("ops@rigforge.test")) // created through the admin API
                .andExpect(jsonPath("$.movements[3].reason").value("Product created"));
        send(get("/api/admin/inventory/" + id + "?movements=2"), admin(), null).andExpect(jsonPath("$.movements", hasSize(2)));

        // a reason is required; so are a type, a sane quantity and the version
        long v = versionOf(id);
        for (String bad : new String[] {
                "{\"type\":\"RESTOCK\",\"quantity\":1,\"expectedVersion\":" + v + "}",
                "{\"type\":\"RESTOCK\",\"quantity\":1,\"reason\":\"  \",\"expectedVersion\":" + v + "}",
                "{\"quantity\":1,\"reason\":\"x\",\"expectedVersion\":" + v + "}",
                "{\"type\":\"RESTOCK\",\"reason\":\"x\",\"expectedVersion\":" + v + "}",
                "{\"type\":\"RESTOCK\",\"quantity\":-4,\"reason\":\"x\",\"expectedVersion\":" + v + "}",
                "{\"type\":\"RESTOCK\",\"quantity\":1,\"reason\":\"x\"}",
                "{\"type\":\"RESTOCK\",\"quantity\":0,\"reason\":\"x\",\"expectedVersion\":" + v + "}",
                "{\"type\":\"SALE\",\"quantity\":1,\"reason\":\"x\",\"expectedVersion\":" + v + "}"}) {
            send(post("/api/admin/inventory/" + id + "/adjustments"), admin(), bad).andExpect(status().isBadRequest());
        }
        send(post("/api/admin/inventory/" + id + "/adjustments"), admin(),
                "{\"type\":\"RESTOCK\",\"quantity\":1,\"expectedVersion\":" + v + "}")
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));
        assertThat(versionOf(id)).isEqualTo(v); // none of the rejected requests changed anything
        send(post("/api/admin/inventory/987654321/adjustments"), admin(),
                "{\"type\":\"RESTOCK\",\"quantity\":1,\"reason\":\"x\",\"expectedVersion\":0}").andExpect(status().isNotFound());
    }

    @Test
    void onHandCanNeverGoBelowWhatOpenOrdersHaveReserved() throws Exception {
        long id = product("Held " + SEQ.incrementAndGet(), 10, brandId("Corsair"), categoryId("RAM"), null);
        catalog.reserveAndPublish("evt-" + id + "-a", 500_000L + id, List.of(new SagaEvents.LineItem(id, 4)));

        send(get("/api/admin/inventory/" + id), admin(), null)
                .andExpect(jsonPath("$.stock.onHand").value(10)).andExpect(jsonPath("$.stock.reserved").value(4))
                .andExpect(jsonPath("$.stock.available").value(6));
        // writing off 7 would leave 3 on hand while 4 are reserved
        adjust(id, "WRITE_OFF", 7, "Damaged", versionOf(id)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("UNPROCESSABLE_ENTITY"))
                .andExpect(jsonPath("$.message").value(containsString("4 units reserved")))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("quantity"));
        adjust(id, "ADJUSTMENT", 3, "Recount", versionOf(id)).andExpect(status().isUnprocessableContent());
        // exactly the reserved units is allowed, and reservations survive the change
        adjust(id, "ADJUSTMENT", 4, "Recount", versionOf(id)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.stock.onHand").value(4)).andExpect(jsonPath("$.stock.reserved").value(4))
                .andExpect(jsonPath("$.stock.available").value(0)).andExpect(jsonPath("$.stock.status").value("OUT_OF_STOCK"));
        // releasing the order afterwards still works: nothing was lost
        catalog.releaseReservation("evt-" + id + "-b", 500_000L + id);
        send(get("/api/admin/inventory/" + id), admin(), null)
                .andExpect(jsonPath("$.stock.onHand").value(4)).andExpect(jsonPath("$.stock.reserved").value(0))
                .andExpect(jsonPath("$.stock.available").value(4));
    }

    @Test
    void aStaleVersionIsRejectedAndConcurrentEditsCannotBothSucceed() throws Exception {
        long id = product("Race " + SEQ.incrementAndGet(), 10, brandId("Corsair"), categoryId("RAM"), null);
        long seen = versionOf(id);

        adjust(id, "RESTOCK", 5, "First admin", seen).andExpect(status().isCreated());
        adjust(id, "RESTOCK", 5, "Second admin, same screen", seen).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("Reload")));
        send(get("/api/admin/inventory/" + id), admin(), null).andExpect(jsonPath("$.stock.onHand").value(15));

        // true concurrency: two admins submit against the same version at the same moment
        long same = versionOf(id);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Callable<Integer>> tasks = List.of(
                () -> { go.await(); return adjust(id, "RESTOCK", 100, "A", same).andReturn().getResponse().getStatus(); },
                () -> { go.await(); return adjust(id, "RESTOCK", 1000, "B", same).andReturn().getResponse().getStatus(); });
        List<Future<Integer>> futures = tasks.stream().map(pool::submit).toList();
        go.countDown();
        List<Integer> statuses = List.of(futures.get(0).get(), futures.get(1).get());
        pool.shutdown();
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        int onHand = body(send(get("/api/admin/inventory/" + id), admin(), null)).get("stock").get("onHand").asInt();
        assertThat(onHand).isIn(115, 1015); // exactly one of the two applied, never both, never a lost update
        assertThat(jdbc.queryForObject("SELECT count(*) FROM inventory_movement WHERE product_id = ? AND type = 'RESTOCK'",
                Integer.class, id)).isEqualTo(2);
    }

    @Test
    void anOrderPlacedBetweenReadingAndSavingMakesTheEditConflictInsteadOfLosingTheReservation() throws Exception {
        long id = product("Saga " + SEQ.incrementAndGet(), 10, brandId("Corsair"), categoryId("RAM"), null);
        long seen = versionOf(id);
        catalog.reserveAndPublish("evt-" + id + "-s", 600_000L + id, List.of(new SagaEvents.LineItem(id, 3)));

        adjust(id, "ADJUSTMENT", 12, "Recount", seen).andExpect(status().isConflict());
        send(get("/api/admin/inventory/" + id), admin(), null).andExpect(jsonPath("$.stock.reserved").value(3))
                .andExpect(jsonPath("$.stock.onHand").value(10));
        adjust(id, "ADJUSTMENT", 12, "Recount", versionOf(id)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.stock.onHand").value(12)).andExpect(jsonPath("$.stock.reserved").value(3));
    }

    @Test
    void orderEventsAreRecordedAsSystemMovementsAndASaleLeavesOnHand() throws Exception {
        long id = product("Flow " + SEQ.incrementAndGet(), 10, brandId("Corsair"), categoryId("RAM"), null);
        long order = 700_000L + id;
        catalog.reserveAndPublish("evt-" + id + "-1", order, List.of(new SagaEvents.LineItem(id, 4)));
        catalog.commitReservation("evt-" + id + "-2", order);
        catalog.commitReservation("evt-" + id + "-2", order); // duplicate delivery changes nothing

        send(get("/api/admin/inventory/" + id), admin(), null)
                .andExpect(jsonPath("$.stock.onHand").value(6)).andExpect(jsonPath("$.stock.reserved").value(0))
                .andExpect(jsonPath("$.stock.available").value(6))
                .andExpect(jsonPath("$.movements[*].type", contains("SALE", "RESERVATION", "INITIAL")))
                .andExpect(jsonPath("$.movements[0].onHandDelta").value(-4))
                .andExpect(jsonPath("$.movements[0].reservedDelta").value(-4))
                .andExpect(jsonPath("$.movements[0].actor").value("system"))
                .andExpect(jsonPath("$.movements[0].orderId").value(order))
                .andExpect(jsonPath("$.movements[1].reservedDelta").value(4))
                .andExpect(jsonPath("$.movements[1].onHandDelta").value(0));

        // cancelling after the sale puts the units back
        catalog.releaseReservation("evt-" + id + "-3", order);
        send(get("/api/admin/inventory/" + id), admin(), null)
                .andExpect(jsonPath("$.stock.onHand").value(10)).andExpect(jsonPath("$.stock.available").value(10))
                .andExpect(jsonPath("$.movements[0].type").value("RELEASE"))
                .andExpect(jsonPath("$.movements[0].onHandDelta").value(4));

        // an unsold reservation that is cancelled is a release of the hold only
        long order2 = order + 1;
        catalog.reserveAndPublish("evt-" + id + "-4", order2, List.of(new SagaEvents.LineItem(id, 2)));
        catalog.releaseReservation("evt-" + id + "-5", order2);
        send(get("/api/admin/inventory/" + id), admin(), null)
                .andExpect(jsonPath("$.stock.available").value(10)).andExpect(jsonPath("$.stock.reserved").value(0))
                .andExpect(jsonPath("$.movements[0].reservedDelta").value(-2))
                .andExpect(jsonPath("$.movements[0].onHandDelta").value(0));
    }

    @Test
    void thresholdIsEditablePerProductAndDrivesTheStatus() throws Exception {
        long id = product("Thr " + SEQ.incrementAndGet(), 8, brandId("Corsair"), categoryId("RAM"), null);
        send(get("/api/admin/inventory/" + id), admin(), null).andExpect(jsonPath("$.stock.lowStockThreshold").value(5))
                .andExpect(jsonPath("$.stock.status").value("IN_STOCK"));
        send(patch("/api/admin/inventory/" + id + "/threshold"), admin(), "{\"lowStockThreshold\":10}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.lowStockThreshold").value(10))
                .andExpect(jsonPath("$.status").value("LOW_STOCK"));
        send(patch("/api/admin/inventory/" + id + "/threshold"), admin(), "{\"lowStockThreshold\":0}")
                .andExpect(jsonPath("$.status").value("IN_STOCK"));
        for (String bad : new String[] {"{\"lowStockThreshold\":-1}", "{}", "{\"lowStockThreshold\":2000000}"}) {
            send(patch("/api/admin/inventory/" + id + "/threshold"), admin(), bad).andExpect(status().isBadRequest());
        }
        send(patch("/api/admin/inventory/" + id + "/threshold"), admin(), "{\"lowStockThreshold\":3,\"expectedVersion\":999999}")
                .andExpect(status().isConflict());
        send(patch("/api/admin/inventory/987654321/threshold"), admin(), "{\"lowStockThreshold\":3}").andExpect(status().isNotFound());
    }

    @Test
    void csvExportFollowsTheFiltersAndNeutralisesSpreadsheetFormulas() throws Exception {
        String tag = "Csv" + SEQ.incrementAndGet();
        product(tag + " plain, with comma", 4, brandId("Corsair"), categoryId("RAM"), null);
        product("=SUM(1+1) " + tag, 9, brandId("Kingston"), categoryId("Storage"), null);

        send(get("/api/admin/inventory/export").param("q", tag).param("sort", "name_asc"), admin(), null)
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("rigforge-inventory.csv")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(containsString("SKU,Product,Brand,Category,Subcategory,On hand,Reserved,Available")))
                .andExpect(content().string(containsString("\"" + tag + " plain, with comma\",\"Corsair\",\"RAM\"")))
                .andExpect(content().string(containsString("\"'=SUM(1+1)")))
                .andExpect(content().string(not(containsString("\"=SUM("))));
        send(get("/api/admin/inventory/export").param("q", tag).param("status", "LOW_STOCK"), admin(), null)
                .andExpect(content().string(containsString(tag + " plain, with comma")))
                .andExpect(content().string(not(containsString("SUM(1+1)"))));
    }

    @Test
    void productCreationAssignsAUniqueSkuAndStartsTheHistory() throws Exception {
        long a = product("Sku " + SEQ.incrementAndGet(), 1, brandId("Corsair"), categoryId("RAM"), null);
        long b = product("Sku " + SEQ.incrementAndGet(), 1, brandId("Corsair"), categoryId("RAM"), null);
        send(get("/api/products/" + a), null, null).andExpect(jsonPath("$.sku").value("RF-%06d".formatted(a)));
        send(get("/api/products/" + b), null, null).andExpect(jsonPath("$.sku").value("RF-%06d".formatted(b)));
        send(get("/api/admin/inventory/" + a), admin(), null).andExpect(jsonPath("$.movements[0].type").value("INITIAL"))
                .andExpect(jsonPath("$.movements[0].onHandAfter").value(1));
        // editing the product's stock figure is recorded too
        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/products/" + a), admin(), """
                {"name":"Sku renamed","price":100,"stockQuantity":6,"brandId":%d,"categoryId":%d}
                """.formatted(brandId("Corsair"), categoryId("RAM"))).andExpect(status().isOk());
        send(get("/api/admin/inventory/" + a), admin(), null).andExpect(jsonPath("$.movements[0].type").value("ADJUSTMENT"))
                .andExpect(jsonPath("$.movements[0].onHandDelta").value(5)).andExpect(jsonPath("$.stock.onHand").value(6));
    }
}
