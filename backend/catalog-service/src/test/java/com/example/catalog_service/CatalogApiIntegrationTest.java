package com.example.catalog_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = {"spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false", "app.outbox.enabled=false"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class CatalogApiIntegrationTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
        properties.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
    }

    private static final AtomicInteger UNIQUE = new AtomicInteger();

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private static RequestPostProcessor admin() { return user("admin@example.com").authorities(
            new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN")); }
    private static RequestPostProcessor buyer() { return user("buyer@example.com").authorities(
            new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_USER")); }

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            RequestPostProcessor who, String body) throws Exception {
        if (who != null) request = request.with(who);
        if (body != null) request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(request);
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private long idOfCategory(String name) throws Exception {
        for (JsonNode category : body(send(get("/api/categories"), null, null).andExpect(status().isOk()))) {
            if (category.get("name").asText().equals(name)) return category.get("id").asLong();
        }
        throw new AssertionError("category " + name + " missing");
    }

    private long idOfSubcategory(long categoryId, String name) throws Exception {
        for (JsonNode sub : body(send(get("/api/categories/" + categoryId + "/subcategories"), null, null))) {
            if (sub.get("name").asText().equals(name)) return sub.get("id").asLong();
        }
        throw new AssertionError("subcategory " + name + " missing");
    }

    private long idOfBrand(String name) throws Exception {
        for (JsonNode brand : body(send(get("/api/brands"), null, null))) {
            if (brand.get("name").asText().equals(name)) return brand.get("id").asLong();
        }
        throw new AssertionError("brand " + name + " missing");
    }

    private long createProduct(String name, String price, int stock, long brand, long category, Long subcategory)
            throws Exception {
        String sub = subcategory == null ? "null" : subcategory.toString();
        return body(send(post("/api/products"), admin(), """
                {"name":"%s","price":%s,"stockQuantity":%d,"brandId":%d,"categoryId":%d,"subcategoryId":%s}
                """.formatted(name, price, stock, brand, category, sub)).andExpect(status().isCreated())).get("id")
                .asLong();
    }

    @Test
    void productPagesCarryAGalleryAndSpecsThatListsLeaveOut() throws Exception {
        long intel = idOfBrand("Intel");
        long cpu = idOfCategory("Processor (CPU)");
        String tag = "Gallery " + UNIQUE.incrementAndGet();
        long id = body(send(post("/api/products"), admin(), """
                {"name":"%s","price":15000,"stockQuantity":3,"brandId":%d,"categoryId":%d,
                 "imageUrl":"https://img.example/main.png",
                 "images":["https://img.example/side.png"," https://img.example/box.png "],
                 "specs":[{"label":"Cores","value":"6"},{"label":"Socket","value":" LGA1200 "}]}
                """.formatted(tag, intel, cpu)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.images", hasSize(2)))).get("id").asLong();

        send(get("/api/products/" + id), null, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.images[1]").value("https://img.example/box.png"))
                .andExpect(jsonPath("$.specs[*].label", contains("Cores", "Socket")))
                .andExpect(jsonPath("$.specs[1].value").value("LGA1200"));
        // lists stay light
        send(get("/api/products").param("q", tag), null, null)
                .andExpect(jsonPath("$.content[0].name").value(tag))
                .andExpect(jsonPath("$.content[0].images").doesNotExist())
                .andExpect(jsonPath("$.content[0].specs").doesNotExist());

        // an edit that does not mention them keeps both; an empty list clears one
        send(put("/api/products/" + id), admin(), """
                {"name":"%s","price":14000,"stockQuantity":3,"brandId":%d,"categoryId":%d}
                """.formatted(tag, intel, cpu)).andExpect(status().isOk())
                .andExpect(jsonPath("$.images", hasSize(2))).andExpect(jsonPath("$.specs", hasSize(2)));
        send(put("/api/products/" + id), admin(), """
                {"name":"%s","price":14000,"stockQuantity":3,"brandId":%d,"categoryId":%d,"images":[]}
                """.formatted(tag, intel, cpu)).andExpect(status().isOk())
                .andExpect(jsonPath("$.images", hasSize(0))).andExpect(jsonPath("$.specs", hasSize(2)));

        // bad gallery addresses and blank spec rows are field errors
        send(put("/api/products/" + id), admin(), """
                {"name":"%s","price":14000,"stockQuantity":3,"brandId":%d,"categoryId":%d,
                 "images":["not a url"],"specs":[{"label":"","value":"x"}]}
                """.formatted(tag, intel, cpu)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void publicReadsWorkAnonymouslyAndSeedDataIsServedWithNestedSubcategories() throws Exception {
        send(get("/api/categories"), null, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name=='RAM')].subcategories[*].name")
                        .value(containsInAnyOrder("Desktop DDR4", "Desktop DDR5", "Laptop SO-DIMM")))
                .andExpect(jsonPath("$[?(@.name=='Mouse')].subcategories").value(hasSize(1)));
        send(get("/api/brands"), null, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name=='RigForge')]").exists());
        long ram = idOfCategory("RAM");
        send(get("/api/categories/" + ram + "/subcategories"), null, null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));
        send(get("/api/products"), null, null).andExpect(status().isOk());
        send(get("/api/products/facets"), null, null).andExpect(status().isOk());
    }

    @Test
    void onlyAdminsCanWriteAndInactiveRecordsAreAdminOnly() throws Exception {
        String brand = "{\"name\":\"Writer " + UNIQUE.incrementAndGet() + "\"}";
        long ram = idOfCategory("RAM");
        long intel = idOfBrand("Intel");
        String[][] writes = {
                {"POST", "/api/brands"}, {"PUT", "/api/brands/" + intel}, {"PATCH", "/api/brands/" + intel + "/deactivate"},
                {"POST", "/api/categories"}, {"PUT", "/api/categories/" + ram},
                {"PATCH", "/api/categories/" + ram + "/deactivate"}, {"POST", "/api/categories/" + ram + "/subcategories"},
                {"PUT", "/api/subcategories/1"}, {"PATCH", "/api/subcategories/1/deactivate"},
                {"DELETE", "/api/categories/" + ram}, {"DELETE", "/api/subcategories/1"},
                {"POST", "/api/products"}, {"PUT", "/api/products/1"}, {"DELETE", "/api/products/1"}};
        for (String[] write : writes) {
            var request = switch (write[0]) {
                case "POST" -> post(write[1]);
                case "PUT" -> put(write[1]);
                case "PATCH" -> patch(write[1]);
                default -> delete(write[1]);
            };
            send(request, null, brand).andExpect(status().isUnauthorized());
            send(request, buyer(), brand).andExpect(status().isForbidden());
        }
        send(get("/api/brands?includeInactive=true"), null, null).andExpect(status().isForbidden());
        send(get("/api/brands?includeInactive=true"), buyer(), null).andExpect(status().isForbidden());
        send(get("/api/brands?includeInactive=true"), admin(), null).andExpect(status().isOk());
        send(get("/api/categories?includeInactive=true"), null, null).andExpect(status().isForbidden());
    }

    @Test
    void duplicateNamesReturn409WithAFieldErrorInTheSharedErrorFormat() throws Exception {
        send(post("/api/brands"), admin(), "{\"name\":\"asus\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409)).andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.path").value("/api/brands")).andExpect(jsonPath("$.traceId").exists())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        send(post("/api/categories"), admin(), "{\"name\":\"ram\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        long ram = idOfCategory("RAM");
        send(post("/api/categories/" + ram + "/subcategories"), admin(), "{\"name\":\"desktop ddr5\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        // same subcategory name under a different parent is fine
        long cpu = idOfCategory("Processor (CPU)");
        send(post("/api/categories/" + cpu + "/subcategories"), admin(), "{\"name\":\"Desktop DDR5\"}")
                .andExpect(status().isCreated());
        send(post("/api/brands"), admin(), "{\"name\":\"\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        send(put("/api/brands/999999"), admin(), "{\"name\":\"Nope\"}").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void productSubcategoryMustBelongToItsCategory() throws Exception {
        long cpu = idOfCategory("Processor (CPU)");
        long ram = idOfCategory("RAM");
        long ddr5 = idOfSubcategory(ram, "Desktop DDR5");
        long intel = idOfBrand("Intel");
        send(post("/api/products"), admin(), """
                {"name":"Mismatch","price":10,"stockQuantity":1,"brandId":%d,"categoryId":%d,"subcategoryId":%d}
                """.formatted(intel, cpu, ddr5)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("subcategoryId"));
        send(post("/api/products"), admin(), """
                {"name":"No brand","price":10,"stockQuantity":1,"categoryId":%d}
                """.formatted(cpu)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("brandId"));
        long id = createProduct("Matching " + UNIQUE.incrementAndGet(), "10", 1, intel, ram, ddr5);
        send(get("/api/products/" + id), null, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("RAM")).andExpect(jsonPath("$.subCategory").value("Desktop DDR5"))
                .andExpect(jsonPath("$.brand").value("Intel")).andExpect(jsonPath("$.brandId").value(intel));
        // moving the product to another category without clearing the subcategory is refused too
        send(put("/api/products/" + id), admin(), """
                {"name":"Matching","price":10,"stockQuantity":1,"brandId":%d,"categoryId":%d,"subcategoryId":%d}
                """.formatted(intel, cpu, ddr5)).andExpect(status().isBadRequest());
    }

    @Test
    void filtersAndFacetsCombineAndSort() throws Exception {
        String tag = "Flt" + UNIQUE.incrementAndGet();
        long ram = idOfCategory("RAM");
        long storage = idOfCategory("Storage");
        long ddr4 = idOfSubcategory(ram, "Desktop DDR4");
        long ddr5 = idOfSubcategory(ram, "Desktop DDR5");
        long nvme = idOfSubcategory(storage, "NVMe SSD");
        long corsair = idOfBrand("Corsair");
        long kingston = idOfBrand("Kingston");
        createProduct(tag + " A", "3000", 5, corsair, ram, ddr4);
        createProduct(tag + " B", "6000", 0, corsair, ram, ddr5);
        createProduct(tag + " C", "9000", 2, kingston, ram, ddr5);
        createProduct(tag + " D", "4500", 7, kingston, storage, nvme);

        send(get("/api/products?q=" + tag + "&sort=price_asc"), null, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[*].name").value(org.hamcrest.Matchers.contains(
                        tag + " A", tag + " D", tag + " B", tag + " C")));
        send(get("/api/products?q=" + tag + "&sort=price_desc&size=1"), null, null)
                .andExpect(jsonPath("$.content[0].name").value(tag + " C"))
                .andExpect(jsonPath("$.totalPages").value(4));
        send(get("/api/products?q=" + tag + "&sort=newest"), null, null)
                .andExpect(jsonPath("$.content[0].name").value(tag + " D"));
        send(get("/api/products?q=" + tag + "&sort=name"), null, null)
                .andExpect(jsonPath("$.content[0].name").value(tag + " A"));
        send(get("/api/products?q=" + tag + "&categoryId=" + ram), null, null).andExpect(jsonPath("$.totalElements").value(3));
        send(get("/api/products?q=" + tag + "&subcategoryId=" + ddr5), null, null)
                .andExpect(jsonPath("$.totalElements").value(2));
        send(get("/api/products?q=" + tag + "&brandId=" + corsair), null, null)
                .andExpect(jsonPath("$.totalElements").value(2));
        send(get("/api/products?q=" + tag + "&brandId=" + corsair + "&brandId=" + kingston), null, null)
                .andExpect(jsonPath("$.totalElements").value(4));
        send(get("/api/products?q=" + tag + "&minPrice=4000&maxPrice=6000"), null, null)
                .andExpect(jsonPath("$.totalElements").value(2));
        send(get("/api/products?q=" + tag + "&inStock=true"), null, null).andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].name").value(not(org.hamcrest.Matchers.hasItem(tag + " B"))));
        send(get("/api/products?q=" + tag + "&inStock=false"), null, null).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value(tag + " B"));
        send(get("/api/products?q=" + tag + "&categoryId=" + ram + "&brandId=" + kingston + "&inStock=true&minPrice=8000"),
                null, null).andExpect(jsonPath("$.totalElements").value(1));
        send(get("/api/products?q=kingston+" + tag), null, null).andExpect(jsonPath("$.totalElements").value(0));
        send(get("/api/products?q=%25"), null, null).andExpect(jsonPath("$.totalElements").value(0));
        send(get("/api/products?sort=bogus"), null, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("sort"));
        send(get("/api/products?minPrice=10&maxPrice=5"), null, null).andExpect(status().isBadRequest());
        send(get("/api/products?sortBy=price&direction=desc&q=" + tag), null, null)
                .andExpect(jsonPath("$.content[0].name").value(tag + " C"));

        // facets: each dimension ignores its own filter; others narrow it
        JsonNode all = body(send(get("/api/products/facets?q=" + tag), null, null).andExpect(status().isOk()));
        assertThat(facet(all.get("brands"), "Corsair")).isEqualTo(2);
        assertThat(facet(all.get("brands"), "Kingston")).isEqualTo(2);
        assertThat(facet(all.get("categories"), "RAM")).isEqualTo(3);
        assertThat(facet(all.get("categories"), "Storage")).isEqualTo(1);
        assertThat(facet(all.get("subcategories"), "Desktop DDR5")).isEqualTo(2);
        assertThat(all.get("minPrice").decimalValue()).isEqualByComparingTo("3000");
        assertThat(all.get("maxPrice").decimalValue()).isEqualByComparingTo("9000");

        JsonNode narrowed = body(send(get("/api/products/facets?q=" + tag + "&categoryId=" + ram + "&brandId=" + corsair),
                null, null));
        assertThat(facet(narrowed.get("brands"), "Kingston")).isEqualTo(1); // brand facet ignores the brand filter
        assertThat(facet(narrowed.get("brands"), "Corsair")).isEqualTo(2);
        assertThat(facet(narrowed.get("categories"), "Storage")).isZero();  // brand filter still narrows categories
        assertThat(facet(narrowed.get("categories"), "RAM")).isEqualTo(2);
        assertThat(facet(narrowed.get("subcategories"), "NVMe SSD")).isZero(); // category filter still applies
        send(get("/api/products/facets?minPrice=10&maxPrice=5"), null, null).andExpect(status().isBadRequest());
    }

    private static long facet(JsonNode facets, String name) {
        for (JsonNode node : facets) {
            if (node.get("name").asText().equals(name)) return node.get("count").asLong();
        }
        return 0;
    }

    @Test
    void subcategoriesAndCategoriesCanBeDeletedOnceNoLiveProductUsesThem() throws Exception {
        long brand = idOfBrand("Intel");
        long category = body(send(post("/api/categories"), admin(), "{\"name\":\"Doomed " + UNIQUE.incrementAndGet() + "\"}")
                .andExpect(status().isCreated())).get("id").asLong();
        long keep = body(send(post("/api/categories/" + category + "/subcategories"), admin(), "{\"name\":\"Keep\"}")
                .andExpect(status().isCreated())).get("id").asLong();
        long drop = body(send(post("/api/categories/" + category + "/subcategories"), admin(), "{\"name\":\"Drop\"}")
                .andExpect(status().isCreated())).get("id").asLong();
        long live = createProduct("Live " + UNIQUE.incrementAndGet(), "10", 1, brand, category, keep);
        long gone = createProduct("Gone " + UNIQUE.incrementAndGet(), "10", 1, brand, category, drop);
        send(delete("/api/products/" + gone), admin(), null).andExpect(status().isNoContent());

        // a subcategory used only by a deleted product can go; one with a live product cannot
        send(delete("/api/subcategories/" + drop), admin(), null).andExpect(status().isNoContent());
        send(get("/api/categories/" + category + "/subcategories?includeInactive=true"), admin(), null)
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].id").value(keep));
        send(delete("/api/subcategories/" + keep), admin(), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Subcategory still has 1 product; move or delete them first"));
        send(delete("/api/categories/" + category), admin(), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Category still has 1 product; move or delete them first"));

        // once the live product is moved away, the category goes with its remaining subcategory
        send(put("/api/products/" + live), admin(), """
                {"name":"Moved","price":10,"stockQuantity":1,"brandId":%d,"categoryId":%d}
                """.formatted(brand, idOfCategory("Mouse"))).andExpect(status().isOk());
        send(delete("/api/categories/" + category), admin(), null).andExpect(status().isNoContent());
        send(get("/api/categories?includeInactive=true"), admin(), null)
                .andExpect(jsonPath("$[?(@.id==" + category + ")]").isEmpty());
        send(delete("/api/categories/" + category), admin(), null).andExpect(status().isNotFound());
        send(delete("/api/subcategories/" + keep), admin(), null).andExpect(status().isNotFound());
        send(get("/api/products/" + live), null, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryId").value(idOfCategory("Mouse")));

        // the fallback category is never deleted
        send(delete("/api/categories/" + idOfCategory("Uncategorised")), admin(), null).andExpect(status().isConflict());
    }

    @Test
    void deactivationRulesAndInactiveVisibility() throws Exception {
        // brand: deactivate even though products use it; it leaves the public list but products stay visible
        long brand = body(send(post("/api/brands"), admin(), "{\"name\":\"Retiring " + UNIQUE.incrementAndGet() + "\"}")
                .andExpect(status().isCreated())).get("id").asLong();
        long category = body(send(post("/api/categories"), admin(), "{\"name\":\"Cat " + UNIQUE.incrementAndGet() + "\"}")
                .andExpect(status().isCreated())).get("id").asLong();
        long sub = body(send(post("/api/categories/" + category + "/subcategories"), admin(), "{\"name\":\"Sub\"}")
                .andExpect(status().isCreated())).get("id").asLong();
        long product = createProduct("Kept " + UNIQUE.incrementAndGet(), "10", 1, brand, category, sub);

        // category with an active subcategory / products cannot be deactivated
        send(patch("/api/categories/" + category + "/deactivate"), admin(), null).andExpect(status().isConflict());
        send(patch("/api/subcategories/" + sub + "/deactivate"), admin(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        send(patch("/api/categories/" + category + "/deactivate"), admin(), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("0 active subcategories and 1 product;")));
        // once the product is reassigned (here: removed from the shop) the category can be switched off
        send(delete("/api/products/" + product), admin(), null).andExpect(status().isNoContent());
        send(patch("/api/categories/" + category + "/deactivate"), admin(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        long other = createProduct("Branded " + UNIQUE.incrementAndGet(), "10", 1, brand, idOfCategory("Mouse"), null);
        send(patch("/api/brands/" + brand + "/deactivate"), admin(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        send(get("/api/brands"), null, null).andExpect(jsonPath("$[?(@.id==" + brand + ")]").isEmpty());
        send(get("/api/brands?includeInactive=true"), admin(), null).andExpect(jsonPath("$[?(@.id==" + brand + ")]").exists());
        send(get("/api/products/" + other), null, null).andExpect(status().isOk());
        // hidden from public category list, visible to admins; cannot be picked for new products
        send(get("/api/categories"), null, null).andExpect(jsonPath("$[?(@.id==" + category + ")]").isEmpty());
        send(get("/api/categories?includeInactive=true"), admin(), null)
                .andExpect(jsonPath("$[?(@.id==" + category + ")]").exists());
        send(post("/api/products"), admin(), """
                {"name":"New","price":10,"stockQuantity":1,"brandId":%d,"categoryId":%d}
                """.formatted(brand, idOfCategory("Mouse"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("brandId"));
        // an existing product keeps its retired brand when edited
        send(put("/api/products/" + other), admin(), """
                {"name":"Branded edited","price":11,"stockQuantity":1,"brandId":%d,"categoryId":%d}
                """.formatted(brand, idOfCategory("Mouse"))).andExpect(status().isOk());
        // reactivate through PUT
        send(put("/api/brands/" + brand), admin(), "{\"name\":\"Retired Again\",\"active\":true}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void reorderingIsDoneWithDisplayOrderOnUpdate() throws Exception {
        long category = body(send(post("/api/categories"), admin(), "{\"name\":\"Ord " + UNIQUE.incrementAndGet() + "\"}")
                .andExpect(status().isCreated())).get("id").asLong();
        long first = body(send(post("/api/categories/" + category + "/subcategories"), admin(), "{\"name\":\"One\"}"))
                .get("id").asLong();
        long second = body(send(post("/api/categories/" + category + "/subcategories"), admin(), "{\"name\":\"Two\"}"))
                .get("id").asLong();
        send(get("/api/categories/" + category + "/subcategories"), null, null)
                .andExpect(jsonPath("$[*].name").value(org.hamcrest.Matchers.contains("One", "Two")));
        send(put("/api/subcategories/" + second), admin(), "{\"name\":\"Two\",\"displayOrder\":1}").andExpect(status().isOk());
        send(put("/api/subcategories/" + first), admin(), "{\"name\":\"One\",\"displayOrder\":2}").andExpect(status().isOk());
        send(get("/api/categories/" + category + "/subcategories"), null, null)
                .andExpect(jsonPath("$[*].name").value(org.hamcrest.Matchers.contains("Two", "One")));
    }

    @Test
    void sqlInSearchAndSortParametersIsOnlyEverData() throws Exception {
        createProduct("Injection target " + UNIQUE.incrementAndGet(), "10", 1, idOfBrand("Logitech"), idOfCategory("Mouse"), null);
        int before = body(send(get("/api/products"), null, null)).get("totalElements").asInt();
        for (String attack : new String[] {"' OR '1'='1", "%' OR 1=1 --", "'; DROP TABLE products; --",
                "' UNION SELECT null, null --", "\\' OR 1=1 --"}) {
            send(get("/api/products").param("q", attack), null, null).andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(0)));
            send(get("/api/products/facets").param("q", attack), null, null).andExpect(status().isOk());
            send(get("/api/admin/inventory").param("q", attack), admin(), null).andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(0)));
            send(get("/api/products").param("sort", attack), null, null).andExpect(status().isBadRequest());
            send(get("/api/admin/inventory").param("sort", attack), admin(), null).andExpect(status().isBadRequest());
            send(get("/api/products").param("categoryId", attack), null, null).andExpect(status().isBadRequest());
        }
        // a wildcard is searched for literally instead of matching everything
        send(get("/api/products").param("q", "%"), null, null).andExpect(jsonPath("$.content", hasSize(0)));
        assertThat(body(send(get("/api/products"), null, null)).get("totalElements").asInt()).isEqualTo(before);
    }

    @Test
    void onlyWebAddressesAreAcceptedAsTheMainImage() throws Exception {
        String request = """
                {"name":"Image check","price":10,"stockQuantity":1,"brandId":%d,"categoryId":%d,"imageUrl":"%s"}""";
        for (String image : new String[] {"javascript:alert(1)", "data:text/html;base64,PHNjcmlwdD4=", "//evil.example/x.png"}) {
            send(post("/api/products"), admin(), request.formatted(idOfBrand("Logitech"), idOfCategory("Mouse"), image))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("imageUrl"));
        }
        for (String image : new String[] {"", "https://img.example/a.png"}) {
            send(post("/api/products"), admin(), request.formatted(idOfBrand("Logitech"), idOfCategory("Mouse"), image))
                    .andExpect(status().isCreated());
        }
    }

    @Test
    void anEndlessSearchTextIsCutShortInsteadOfBeingRun() throws Exception {
        send(get("/api/products").param("q", "x".repeat(5000)), null, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
        assertThat(new com.example.catalog_service.dto.ProductFilter(null, null, null, null, null, null, "x".repeat(5000)).query())
                .hasSize(100);
    }
}
