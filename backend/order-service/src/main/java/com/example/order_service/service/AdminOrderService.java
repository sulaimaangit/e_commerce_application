package com.example.order_service.service;

import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.ProductDetails;
import com.example.order_service.dto.AdminOrderDetail;
import com.example.order_service.dto.AdminOrderFilter;
import com.example.order_service.dto.AdminOrderPage;
import com.example.order_service.dto.AdminOrderSummary;
import com.example.order_service.entity.CustomerOrder;
import com.example.order_service.entity.OrderItem;
import com.example.order_service.entity.OrderStatus;
import com.example.order_service.repository.OrderRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Read side of the admin order screens. */
@Service
@RequiredArgsConstructor
public class AdminOrderService {
    private static final Logger log = LoggerFactory.getLogger(AdminOrderService.class);
    private static final Map<String, Sort> SORTS = Map.of(
            "created_desc", Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")),
            "created_asc", Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id")),
            "total_desc", Sort.by(Sort.Order.desc("totalAmount"), Sort.Order.desc("id")),
            "total_asc", Sort.by(Sort.Order.asc("totalAmount"), Sort.Order.asc("id")));

    private final OrderRepository orders;
    private final ProductCatalogClient catalog;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public AdminOrderPage search(AdminOrderFilter filter, String sort, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Page must be non-negative and size must be between 1 and 100");
        }
        Sort order = SORTS.get(sort == null || sort.isBlank() ? "created_desc" : sort);
        if (order == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "sort must be one of created_desc, created_asc, total_desc, total_asc");
        }
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must not be after to");
        }
        Page<CustomerOrder> found = orders.findAll(AdminOrderSpecifications.of(filter, false),
                PageRequest.of(page, size, order));
        Map<Long, Integer> units = new java.util.HashMap<>();
        if (!found.isEmpty()) {
            orders.unitCounts(found.getContent().stream().map(CustomerOrder::getId).toList())
                    .forEach(row -> units.put((Long) row[0], ((Number) row[1]).intValue()));
        }
        Page<AdminOrderSummary> summaries = found.map(o -> AdminOrderSummary.from(o, units.getOrDefault(o.getId(), 0)));
        return AdminOrderPage.from(summaries, statusCounts(filter));
    }

    @Transactional(readOnly = true)
    public AdminOrderDetail detail(Long id) {
        CustomerOrder order = orders.findWithItemsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        Map<Long, ProductDetails> products = lookUpProducts(order);
        List<AdminOrderDetail.Item> items = order.getItems().stream().map(item -> item(item, products.get(item.getProductId())))
                .toList();
        BigDecimal subtotal = order.getItems().stream()
                .map(i -> i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity()))).reduce(BigDecimal.ZERO, BigDecimal::add);
        var totals = new AdminOrderDetail.Totals("INR", subtotal, order.getDiscountAmount(), order.getTaxAmount(),
                order.getShippingAmount(), order.getTotalAmount());
        List<AdminOrderDetail.TimelineEntry> timeline = order.getHistory().stream()
                .map(h -> new AdminOrderDetail.TimelineEntry(h.getFromStatus() == null ? null : h.getFromStatus().name(),
                        h.getToStatus().name(), h.getChangedAt(), h.getChangedBy(), h.getNote())).toList();
        return new AdminOrderDetail(order.getId(), AdminOrderSummary.orderNumber(order.getId()), order.getStatus().name(),
                order.getCreatedAt(), order.getUpdatedAt(),
                new AdminOrderDetail.Customer(order.getCustomerName(), order.getOwnerEmail()), shipping(order), items, totals,
                payment(order), timeline, nextStatus(order.getStatus()),
                order.getStatus() == OrderStatus.PENDING || order.getStatus() == OrderStatus.CONFIRMED);
    }

    private AdminOrderDetail.Shipping shipping(CustomerOrder order) {
        if (order.getShipLine1() == null) return null;
        return new AdminOrderDetail.Shipping(order.getShipName(), order.getShipPhone(), order.getShipLine1(),
                order.getShipLine2(), order.getShipCity(), order.getShipState(), order.getShipPostalCode(),
                order.getShipCountry());
    }

    /** Built only from data this service already holds, so the page never depends on payment-service being up. */
    private AdminOrderDetail.Payment payment(CustomerOrder order) {
        boolean known = order.getPaymentRecordId() != null || order.getPaymentStatus() != null;
        if (!known) {
            return new AdminOrderDetail.Payment(false, "Payment information unavailable", null,
                    order.getPaymentMethod().name(), order.getPaymentProvider(), order.getPaymentIntentId(), null, null,
                    "NONE", null, null);
        }
        return new AdminOrderDetail.Payment(true, null, order.getPaymentRecordId(), order.getPaymentMethod().name(),
                order.getPaymentProvider(), order.getPaymentIntentId(), order.getPaymentStatus(), order.getPaidAt(),
                order.getRefundStatus(), order.getRefundAmount(), order.getRefundedAt());
    }

    private List<String> nextStatus(OrderStatus current) {
        return switch (current) {
            case CONFIRMED -> List.of(OrderStatus.PACKED.name());
            case PACKED -> List.of(OrderStatus.SHIPPED.name());
            case SHIPPED -> List.of(OrderStatus.DELIVERED.name());
            default -> List.of();
        };
    }

    private AdminOrderDetail.Item item(OrderItem item, ProductDetails product) {
        BigDecimal line = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
        return new AdminOrderDetail.Item(item.getProductId(), item.getProductName(),
                product == null ? null : product.imageUrl(), product == null ? null : product.brand(),
                product == null ? null : product.category(), product == null ? null : product.subCategory(),
                item.getUnitPrice(), item.getQuantity(), line);
    }

    /** Best-effort: a missing, deleted or unreachable product leaves its catalog fields empty. */
    private Map<Long, ProductDetails> lookUpProducts(CustomerOrder order) {
        Set<Long> ids = order.getItems().stream().map(OrderItem::getProductId).collect(Collectors.toCollection(TreeSet::new));
        Map<Long, ProductDetails> found = new LinkedHashMap<>();
        for (Long id : ids) {
            try {
                found.put(id, catalog.findById(id));
            } catch (RuntimeException exception) {
                log.debug("Product {} unavailable for order {}: {}", id, order.getId(), exception.toString());
            }
        }
        return found;
    }

    private Map<String, Long> statusCounts(AdminOrderFilter filter) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<CustomerOrder> root = query.from(CustomerOrder.class);
        query.multiselect(root.get("status"), cb.count(root))
                .where(AdminOrderSpecifications.of(filter, true).toPredicate(root, query, cb))
                .groupBy(root.get("status"));
        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
        entityManager.createQuery(query).getResultList()
                .forEach(row -> counts.put(row.get(0, OrderStatus.class), row.get(1, Long.class)));
        Map<String, Long> result = new LinkedHashMap<>();
        for (OrderStatus status : OrderStatus.values()) result.put(status.name(), counts.getOrDefault(status, 0L));
        return result;
    }
}
