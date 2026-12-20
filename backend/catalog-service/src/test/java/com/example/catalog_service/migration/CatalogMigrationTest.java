package com.example.catalog_service.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Proves V6-V8 turn pre-RigForge data into master-data references without losing anything. */
@Testcontainers(disabledWithoutDocker = true)
class CatalogMigrationTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    private Flyway flyway(String target) {
        return Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").target(target).load();
    }

    private int count(Statement statement, String sql) throws SQLException {
        try (ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getInt(1);
        }
    }

    @Test
    void existingProductsAreMappedByNameElseFallBackAndNothingIsLost() throws Exception {
        try (Connection connection = postgres.createConnection(""); Statement s = connection.createStatement()) {
            s.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public");
            flyway("5").migrate();
            s.execute("INSERT INTO categories (name, description) VALUES ('Kitchen', 'legacy admin-made category')");
            s.execute("""
                    INSERT INTO products (name, price, brand, category, sub_category) VALUES
                    ('Seeded match', 100, 'asus', 'ram', 'Desktop DDR5'),
                    ('Legacy category', 10, 'Acme', 'Kitchen', NULL),
                    ('Unmatched', 20, 'Zzz Unknown', 'Widgets', 'Gizmos'),
                    ('Wrong subcategory', 30, 'Corsair', 'RAM', 'Not a real one')""");
            s.execute("INSERT INTO inventory (product_id, available_quantity) SELECT id, 5 FROM products");

            flyway("latest").migrate();

            assertThat(count(s, "SELECT count(*) FROM products")).isEqualTo(4);
            assertThat(count(s, "SELECT count(*) FROM inventory")).isEqualTo(4);
            assertThat(count(s, "SELECT count(*) FROM products WHERE brand_id IS NULL OR category_id IS NULL")).isZero();
            // matched by name, case-insensitively, including the subcategory inside the matched category
            assertThat(count(s, """
                    SELECT count(*) FROM products p JOIN brands b ON b.id = p.brand_id
                    JOIN categories c ON c.id = p.category_id JOIN subcategories sc ON sc.id = p.subcategory_id
                    WHERE p.name = 'Seeded match' AND b.name = 'ASUS' AND c.name = 'RAM' AND sc.name = 'Desktop DDR5'"""))
                    .isEqualTo(1);
            // legacy admin-made category is kept and used
            assertThat(count(s, """
                    SELECT count(*) FROM products p JOIN categories c ON c.id = p.category_id
                    WHERE p.name = 'Legacy category' AND c.name = 'Kitchen'""")).isEqualTo(1);
            assertThat(count(s, """
                    SELECT count(*) FROM products p JOIN brands b ON b.id = p.brand_id
                    WHERE p.name = 'Legacy category' AND b.name = 'Unbranded'""")).isEqualTo(1);
            // no match falls back instead of deleting
            assertThat(count(s, """
                    SELECT count(*) FROM products p JOIN brands b ON b.id = p.brand_id
                    JOIN categories c ON c.id = p.category_id
                    WHERE p.name = 'Unmatched' AND b.name = 'Unbranded' AND c.name = 'Uncategorised'
                    AND p.subcategory_id IS NULL""")).isEqualTo(1);
            assertThat(count(s, "SELECT count(*) FROM products WHERE name = 'Wrong subcategory' AND subcategory_id IS NULL"))
                    .isEqualTo(1);
            // the legacy text is preserved
            assertThat(count(s, "SELECT count(*) FROM products WHERE name = 'Unmatched' AND category = 'Widgets'"))
                    .isEqualTo(1);
        }
    }

    @Test
    void seedIsCompleteAndIdempotent() throws Exception {
        try (Connection connection = postgres.createConnection(""); Statement s = connection.createStatement()) {
            s.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public");
            flyway("latest").migrate();
            assertThat(count(s, "SELECT count(*) FROM categories WHERE name <> 'Uncategorised'")).isEqualTo(17);
            assertThat(count(s, "SELECT count(*) FROM subcategories")).isEqualTo(30);
            assertThat(count(s, "SELECT count(*) FROM brands WHERE name <> 'Unbranded'")).isEqualTo(51);
            assertThat(count(s, "SELECT count(*) FROM subcategories sc JOIN categories c ON c.id = sc.category_id "
                    + "WHERE c.name IN ('Mouse', 'Mouse Pad', 'UPS', 'Cabinet (PC Case)', 'Power Supply (PSU)', "
                    + "'Cables & Accessories')")).isZero();
            assertThat(count(s, "SELECT count(*) FROM subcategories sc JOIN categories c ON c.id = sc.category_id "
                    + "WHERE c.name = 'Graphics Card (GPU)'")).isEqualTo(3);

            Path seed = Path.of("src/main/resources/db/migration/V7__seed_rigforge_catalog.sql");
            s.execute(Files.readString(seed));
            assertThat(count(s, "SELECT count(*) FROM categories")).isEqualTo(18);
            assertThat(count(s, "SELECT count(*) FROM subcategories")).isEqualTo(30);
            assertThat(count(s, "SELECT count(*) FROM brands")).isEqualTo(52);
        }
    }

    @Test
    void databaseRefusesASubcategoryFromAnotherCategory() throws Exception {
        try (Connection connection = postgres.createConnection(""); Statement s = connection.createStatement()) {
            s.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public");
            flyway("latest").migrate();
            int cpuIntel = count(s, "SELECT sc.id FROM subcategories sc JOIN categories c ON c.id = sc.category_id "
                    + "WHERE c.name = 'Processor (CPU)' AND sc.name = 'Intel'");
            int ram = count(s, "SELECT id FROM categories WHERE name = 'RAM'");
            int brand = count(s, "SELECT id FROM brands WHERE name = 'Intel'");
            try {
                s.execute("INSERT INTO products (name, price, sku, brand_id, category_id, subcategory_id) VALUES ('Bad', 1, 'X-1', "
                        + brand + ", " + ram + ", " + cpuIntel + ")");
                throw new AssertionError("composite foreign key should have rejected the row");
            } catch (SQLException expected) {
                assertThat(expected.getMessage()).contains("fk_products_subcategory_in_category");
            }
        }
    }

    @Test
    void inventoryManagementBackfillsSkuHistoryAndDefaultsWithoutTouchingStock() throws Exception {
        try (Connection connection = postgres.createConnection(""); Statement s = connection.createStatement()) {
            s.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public");
            flyway("8").migrate();
            s.execute("INSERT INTO products (name, price, brand_id, category_id) VALUES "
                    + "('Held stock', 100, (SELECT id FROM brands WHERE name = 'Corsair'), "
                    + "(SELECT id FROM categories WHERE name = 'RAM')), "
                    + "('Empty', 50, (SELECT id FROM brands WHERE name = 'Corsair'), "
                    + "(SELECT id FROM categories WHERE name = 'RAM'))");
            s.execute("INSERT INTO inventory (product_id, available_quantity, reserved_quantity) "
                    + "SELECT id, CASE WHEN name = 'Empty' THEN 0 ELSE 7 END, CASE WHEN name = 'Empty' THEN 0 ELSE 3 END "
                    + "FROM products");

            flyway("latest").migrate();

            assertThat(count(s, "SELECT count(*) FROM products WHERE sku = 'RF-' || lpad(id::text, 6, '0')")).isEqualTo(2);
            assertThat(count(s, "SELECT available_quantity FROM inventory i JOIN products p ON p.id = i.product_id "
                    + "WHERE p.name = 'Held stock'")).isEqualTo(7);
            assertThat(count(s, "SELECT count(*) FROM inventory WHERE low_stock_threshold = 5 AND version = 0")).isEqualTo(2);
            // history starts from what each product held: on hand = available + reserved
            assertThat(count(s, "SELECT m.on_hand_after FROM inventory_movement m JOIN products p ON p.id = m.product_id "
                    + "WHERE p.name = 'Held stock' AND m.type = 'INITIAL' AND m.reserved_after = 3 AND m.actor = 'system'"))
                    .isEqualTo(10);
            assertThat(count(s, "SELECT count(*) FROM inventory_movement")).isEqualTo(2);
            // a sold reservation is now a legal state, and SKUs stay unique case-insensitively
            s.execute("INSERT INTO inventory_reservations (order_id, product_id, quantity, status) "
                    + "SELECT 1, product_id, 1, 'COMMITTED' FROM inventory LIMIT 1");
            try {
                s.execute("UPDATE products SET sku = lower(sku) WHERE name = 'Empty'");
                s.execute("UPDATE products SET sku = upper((SELECT sku FROM products WHERE name = 'Empty')) "
                        + "WHERE name = 'Held stock'");
                throw new AssertionError("duplicate SKU should have been rejected");
            } catch (SQLException expected) {
                assertThat(expected.getMessage()).contains("uq_products_sku_ci");
            }
        }
    }
}
