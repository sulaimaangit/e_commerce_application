package com.example.catalog_service.service;

import com.example.catalog_service.dto.AdjustmentRequest;
import com.example.catalog_service.dto.InventoryDetail;
import com.example.catalog_service.dto.InventoryFilter;
import com.example.catalog_service.dto.InventoryPage;
import com.example.catalog_service.dto.InventoryRow;
import com.example.catalog_service.dto.MovementResponse;
import com.example.catalog_service.dto.ThresholdRequest;
import com.example.catalog_service.entity.Inventory;
import com.example.catalog_service.entity.MovementType;
import com.example.catalog_service.entity.Product;
import com.example.catalog_service.exception.ApiErrorResponse;
import com.example.catalog_service.exception.ApiException;
import com.example.catalog_service.outbox.OutboxEventWriter;
import com.example.catalog_service.repository.InventoryMovementRepository;
import com.example.catalog_service.repository.InventoryRepository;
import com.example.catalog_service.repository.ProductRepository;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin view of stock and the only place an admin can change it. */
@Service
@RequiredArgsConstructor
public class InventoryAdminService {
    public static final int EXPORT_LIMIT = 10_000;
    private static final Map<String, String> SORTS = Map.of(
            "name_asc", "lower(p.name) asc, p.id asc",
            "name_desc", "lower(p.name) desc, p.id desc",
            "available_asc", "i.availableQuantity asc, p.id asc",
            "available_desc", "i.availableQuantity desc, p.id asc",
            "updated_desc", "i.updatedAt desc, p.id desc",
            "updated_asc", "i.updatedAt asc, p.id asc");

    private final EntityManager entityManager;
    private final InventoryRepository inventories;
    private final ProductRepository products;
    private final InventoryMovementRepository movements;
    private final InventoryLedger ledger;
    private final OutboxEventWriter outboxEvents;

    // ---------------------------------------------------------------- reads

    @Transactional(readOnly = true)
    public InventoryPage list(InventoryFilter filter, String sort, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.invalid("page must be non-negative and size between 1 and 100", "size",
                    "must be between 1 and 100");
        }
        String order = SORTS.get(sort == null || sort.isBlank() ? "name_asc" : sort);
        if (order == null) {
            throw ApiException.invalid("Unknown sort '" + sort + "'", "sort", "must be one of " + SORTS.keySet());
        }
        Where where = where(filter);
        TypedQuery<Long> count = entityManager.createQuery("select count(i) from Inventory i, Product p where "
                + where.clause, Long.class);
        where.bind(count);
        long total = count.getSingleResult();

        TypedQuery<Object[]> query = entityManager.createQuery("select i, p from Inventory i, Product p "
                + "join fetch p.brand join fetch p.category left join fetch p.subcategory where " + where.clause
                + " order by " + order, Object[].class);
        where.bind(query);
        query.setFirstResult(page * size).setMaxResults(size);
        List<InventoryRow> rows = query.getResultList().stream().map(r -> row((Inventory) r[0], (Product) r[1])).toList();
        return new InventoryPage(rows, page, size, total, (int) Math.ceil(total / (double) size), summary());
    }

    @Transactional(readOnly = true)
    public List<InventoryRow> export(InventoryFilter filter, String sort) {
        InventoryPage page = list(filter, sort, 0, 100);
        List<InventoryRow> all = new ArrayList<>(page.content());
        for (int next = 1; next < page.totalPages() && all.size() < EXPORT_LIMIT; next++) {
            all.addAll(list(filter, sort, next, 100).content());
        }
        return all.size() > EXPORT_LIMIT ? all.subList(0, EXPORT_LIMIT) : all;
    }

    @Transactional(readOnly = true)
    public InventoryDetail detail(Long productId, int movementLimit) {
        int limit = Math.max(1, Math.min(movementLimit, 500));
        Inventory inventory = inventories.findById(productId)
                .orElseThrow(() -> ApiException.notFound("Product not found"));
        Product product = products.findByIdAndDeletedFalse(productId)
                .orElseThrow(() -> ApiException.notFound("Product not found"));
        List<MovementResponse> history = movements
                .findByProductIdOrderByCreatedAtDescIdDesc(productId, PageRequest.of(0, limit)).stream()
                .map(MovementResponse::from).toList();
        return new InventoryDetail(row(inventory, product), history, movements.countByProductId(productId));
    }

    // --------------------------------------------------------------- writes

    /**
     * Applies a restock, write-off or corrected count. The row is read under a lock and must still be at the version
     * the admin saw; on-hand can never drop below what open orders have reserved.
     */
    @Transactional
    public InventoryDetail adjust(Long productId, AdjustmentRequest request, String actor) {
        Product product = products.findByIdAndDeletedFalse(productId)
                .orElseThrow(() -> ApiException.notFound("Product not found"));
        Inventory inventory = inventories.findByProductId(productId)
                .orElseThrow(() -> ApiException.notFound("Product not found"));
        requireVersion(inventory, request.expectedVersion());

        MovementType type = request.type();
        int quantity = request.quantity();
        if ((type == MovementType.RESTOCK || type == MovementType.WRITE_OFF) && quantity < 1) {
            throw ApiException.invalid("Quantity must be at least 1", "quantity", "Enter a quantity of at least 1");
        }
        if (type != MovementType.RESTOCK && type != MovementType.WRITE_OFF && type != MovementType.ADJUSTMENT) {
            throw ApiException.invalid("Only RESTOCK, ADJUSTMENT and WRITE_OFF can be applied", "type",
                    "Choose restock, adjust or write off");
        }
        int reserved = inventory.getReservedQuantity();
        int onHand = inventory.getAvailableQuantity() + reserved;
        int newOnHand = switch (type) {
            case RESTOCK -> Math.addExact(onHand, quantity);
            case WRITE_OFF -> onHand - quantity;
            default -> quantity;
        };
        if (newOnHand < reserved) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "UNPROCESSABLE_ENTITY",
                    "On-hand stock cannot go below the " + reserved + " unit" + (reserved == 1 ? "" : "s")
                            + " reserved by open orders",
                    List.of(new ApiErrorResponse.FieldError("quantity",
                            "Cannot go below the " + reserved + " reserved by open orders (on hand: " + onHand + ")")));
        }
        int delta = newOnHand - onHand;
        if (delta == 0) {
            throw ApiException.invalid("Stock already matches that count", "quantity", "This is already the on-hand count");
        }
        inventory.setAvailableQuantity(newOnHand - reserved);
        inventories.saveAndFlush(inventory);
        ledger.record(inventory, type, delta, 0, request.reason().trim(),
                request.note() == null || request.note().isBlank() ? null : request.note().trim(), actor, null);
        outboxEvents.publish(EventTopics.INVENTORY_EVENTS, productId, new SagaEvents.InventoryAdjusted(productId,
                type.name(), delta, newOnHand, reserved, request.reason().trim(), actor, Instant.now()));
        return detail(productId, 50);
    }

    @Transactional
    public InventoryRow updateThreshold(Long productId, ThresholdRequest request) {
        Product product = products.findByIdAndDeletedFalse(productId)
                .orElseThrow(() -> ApiException.notFound("Product not found"));
        Inventory inventory = inventories.findByProductId(productId)
                .orElseThrow(() -> ApiException.notFound("Product not found"));
        if (request.expectedVersion() != null) requireVersion(inventory, request.expectedVersion());
        inventory.setLowStockThreshold(request.lowStockThreshold());
        inventories.saveAndFlush(inventory);
        return row(inventory, product);
    }

    // -------------------------------------------------------------- helpers

    private void requireVersion(Inventory inventory, Long expected) {
        if (!Objects.equals(inventory.getVersion(), expected)) {
            throw ApiException.conflict("This product's stock was changed by someone else or by a new order. "
                    + "Reload and try again.");
        }
    }

    static String status(int available, int threshold) {
        if (available <= 0) return "OUT_OF_STOCK";
        return available <= threshold ? "LOW_STOCK" : "IN_STOCK";
    }

    private InventoryRow row(Inventory i, Product p) {
        return new InventoryRow(p.getId(), p.getSku(), p.getName(), p.getImageUrl(), p.getBrand().getName(),
                p.getCategory().getName(), p.getSubcategory() == null ? null : p.getSubcategory().getName(),
                i.getAvailableQuantity() + i.getReservedQuantity(), i.getReservedQuantity(), i.getAvailableQuantity(),
                i.getLowStockThreshold(), status(i.getAvailableQuantity(), i.getLowStockThreshold()), i.getUpdatedAt(),
                i.getVersion() == null ? 0 : i.getVersion());
    }

    private InventoryPage.Summary summary() {
        Object[] row = entityManager.createQuery("select count(i), "
                + "coalesce(sum(case when i.availableQuantity > 0 and i.availableQuantity <= i.lowStockThreshold "
                + "then 1 else 0 end), 0), coalesce(sum(case when i.availableQuantity <= 0 then 1 else 0 end), 0) "
                + "from Inventory i, Product p where p.id = i.productId and p.deleted = false", Object[].class)
                .getSingleResult();
        return new InventoryPage.Summary(((Number) row[0]).longValue(), ((Number) row[1]).longValue(),
                ((Number) row[2]).longValue());
    }

    private Where where(InventoryFilter f) {
        StringBuilder clause = new StringBuilder("p.id = i.productId and p.deleted = false");
        Map<String, Object> params = new HashMap<>();
        if (f.query() != null && !f.query().isBlank()) {
            clause.append(" and (lower(p.name) like :q escape '\\' or lower(p.sku) like :q escape '\\')");
            params.put("q", "%" + f.query().trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\")
                    .replace("%", "\\%").replace("_", "\\_") + "%");
        }
        if (f.brandId() != null) {
            clause.append(" and p.brand.id = :brandId");
            params.put("brandId", f.brandId());
        }
        if (f.categoryId() != null) {
            clause.append(" and p.category.id = :categoryId");
            params.put("categoryId", f.categoryId());
        }
        if (f.subcategoryId() != null) {
            clause.append(" and p.subcategory.id = :subcategoryId");
            params.put("subcategoryId", f.subcategoryId());
        }
        if (f.status() != null && !f.status().isBlank()) {
            switch (f.status().trim().toUpperCase(Locale.ROOT)) {
                case "OUT_OF_STOCK" -> clause.append(" and i.availableQuantity <= 0");
                case "LOW_STOCK" -> clause.append(" and i.availableQuantity > 0 and i.availableQuantity <= i.lowStockThreshold");
                case "IN_STOCK" -> clause.append(" and i.availableQuantity > i.lowStockThreshold");
                default -> throw ApiException.invalid("Unknown status '" + f.status() + "'", "status",
                        "must be IN_STOCK, LOW_STOCK or OUT_OF_STOCK");
            }
        }
        return new Where(clause.toString(), params);
    }

    private record Where(String clause, Map<String, Object> params) {
        void bind(TypedQuery<?> query) {
            params.forEach(query::setParameter);
        }
    }
}
