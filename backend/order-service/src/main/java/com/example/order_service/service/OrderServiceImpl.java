package com.example.order_service.service;

import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.ProductDetails;
import com.example.order_service.dto.OrderCreateRequest;
import com.example.order_service.dto.OrderItemRequest;
import com.example.order_service.dto.SalesReportResponse;
import com.example.order_service.entity.CustomerOrder;
import com.example.order_service.entity.OrderItem;
import com.example.order_service.entity.OrderStatus;
import com.example.order_service.idempotency.IdempotencyClaim;
import com.example.order_service.idempotency.IdempotencyCoordinator;
import com.example.order_service.idempotency.IdempotencyResponse;
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.dto.OrderResponse;
import com.example.order_service.cart.service.CartService;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import com.example.order_service.outbox.OutboxEventWriter;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.TreeMap;
import java.util.UUID;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
@Transactional
public class OrderServiceImpl implements OrderService {
    private static final String MARKET_CURRENCY = "INR";
    private static final String CREATE_ENDPOINT = "/api/orders";
    private static final List<OrderStatus> SALES_STATUSES = List.of(OrderStatus.CONFIRMED, OrderStatus.PACKED,
            OrderStatus.SHIPPED, OrderStatus.DELIVERED);
    private final OrderRepository orderRepository;
    private final ProductCatalogClient productCatalogClient;
    private final OutboxEventWriter outboxEvents;
    private final CartService cartService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final IdempotencyCoordinator idempotencyCoordinator;
    private final ObjectMapper objectMapper;

    @Override
    public CustomerOrder create(String ownerEmail, OrderCreateRequest request) {
        PreparedOrder prepared = prepare(request);
        CustomerOrder order = new CustomerOrder();
        order.setOwnerEmail(ownerEmail);
        order.setStatus(OrderStatus.PENDING);
        applyItems(order, prepared);
        CustomerOrder saved = orderRepository.saveAndFlush(order);
        saved.setPaymentAttemptKey("order-" + saved.getId() + "-attempt-1");
        saved = orderRepository.save(saved);
        outboxEvents.publish(EventTopics.ORDER_EVENTS, saved.getId(), new SagaEvents.OrderPlaced(saved.getId(),
                ownerEmail, saved.getTotalAmount(), MARKET_CURRENCY, saved.getPaymentAttemptKey(), eventItems(saved)));
        return saved;
    }

    @Override
    public IdempotencyResponse<OrderResponse> createIdempotent(String ownerEmail, OrderCreateRequest request,
            UUID key) {
        String userId = ownerEmail.toLowerCase(Locale.ROOT);
        IdempotencyClaim claim = idempotencyCoordinator.claim(key, userId, CREATE_ENDPOINT, request);
        if (claim.completed()) {
            return new IdempotencyResponse<>(claim.responseStatus(), readOrderResponse(claim.responseBody()));
        }

        OrderResponse response;
        String responseBody;
        try {
            response = OrderResponse.from(create(ownerEmail, request));
            responseBody = writeResponse(response);
        } catch (RuntimeException exception) {
            idempotencyCoordinator.release(key, userId, CREATE_ENDPOINT);
            throw exception;
        }
        idempotencyCoordinator.complete(key, userId, CREATE_ENDPOINT, HttpStatus.CREATED.value(), responseBody);
        return new IdempotencyResponse<>(HttpStatus.CREATED.value(), response);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CustomerOrder> listMine(String ownerEmail, Pageable pageable) {
        Page<CustomerOrder> page = orderRepository.findAllByOwnerEmailOrderByCreatedAtDesc(ownerEmail, pageable);
        return fetchPageItems(page, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerOrder getMine(String ownerEmail, Long id) {
        return orderRepository.findWithItemsByIdAndOwnerEmail(id, ownerEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }

    @Override
    public CustomerOrder edit(String ownerEmail, Long id, OrderCreateRequest request) {
        CustomerOrder order = getMine(ownerEmail, id);
        requireEditable(order);
        PreparedOrder prepared = prepare(request);
        Long previousPaymentId = order.getPaymentRecordId();
        order.getItems().clear();
        applyItems(order, prepared);
        order.setTotalAmount(prepared.total());
        order.setStatus(OrderStatus.PENDING);
        order.setPaymentIntentId(null);
        order.setPaymentClientSecret(null);
        order.setPaymentRecordId(null);
        order.setPaymentAttemptKey("order-" + id + "-edit-" + UUID.randomUUID());
        CustomerOrder saved = orderRepository.saveAndFlush(order);
        outboxEvents.publish(EventTopics.ORDER_EVENTS, id, new SagaEvents.OrderUpdated(id, ownerEmail,
                saved.getTotalAmount(), MARKET_CURRENCY, saved.getPaymentAttemptKey(), previousPaymentId, eventItems(saved)));
        return saved;
    }

    @Override
    public CustomerOrder cancel(String ownerEmail, Long id) {
        CustomerOrder order = getMine(ownerEmail, id);
        requireEditable(order);
        Long paymentId = order.getPaymentRecordId();
        order.setStatus(OrderStatus.CANCELLED);
        CustomerOrder saved = orderRepository.save(order);
        outboxEvents.publish(EventTopics.ORDER_EVENTS, id, new SagaEvents.OrderCancelled(id, paymentId));
        publishStatusChanged(saved);
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CustomerOrder> listAll(Pageable pageable) {
        Page<CustomerOrder> page = orderRepository.findAllByOrderByCreatedAtDesc(pageable);
        return fetchPageItems(page, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public SalesReportResponse salesReport() {
        BigDecimal grossRevenue = orderRepository.sumTotalAmountByStatusIn(SALES_STATUSES);
        return new SalesReportResponse(MARKET_CURRENCY, orderRepository.countByStatusIn(SALES_STATUSES),
                grossRevenue == null ? BigDecimal.ZERO : grossRevenue,
                orderRepository.countByStatus(OrderStatus.CANCELLED));
    }

    @Override
    public CustomerOrder updateStatus(Long id, OrderStatus newStatus) {
        CustomerOrder order = orderRepository.findWithItemsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!isNext(order.getStatus(), newStatus)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Invalid order status transition: " + order.getStatus() + " to " + newStatus);
        }
        order.setStatus(newStatus);
        CustomerOrder saved = orderRepository.save(order);
        publishStatusChanged(saved);
        return saved;
    }

    @Override
    public void inventoryReserved(Long id) {
        CustomerOrder order = orderRepository.findWithItemsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order.getStatus() == OrderStatus.PENDING && order.getPaymentIntentId() == null) {
            outboxEvents.publish(EventTopics.PAYMENT_EVENTS, id, new SagaEvents.PaymentIntentRequested(id,
                    order.getOwnerEmail(), order.getTotalAmount(), MARKET_CURRENCY, order.getPaymentAttemptKey()));
        }
    }

    @Override
    public void inventoryReservationFailed(Long id, String reason) {
        CustomerOrder order = orderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order.getStatus() == OrderStatus.PENDING) {
            order.setStatus(OrderStatus.CANCELLED);
            CustomerOrder saved = orderRepository.save(order);
            publishStatusChanged(saved);
        }
    }

    @Override
    public void paymentIntentCreated(Long id, Long paymentId, String idempotencyKey,
            String gatewayIntentId, String clientSecret) {
        CustomerOrder order = orderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order.getStatus() != OrderStatus.PENDING || !idempotencyKey.equals(order.getPaymentAttemptKey())) {
            outboxEvents.publish(EventTopics.PAYMENT_EVENTS, id,
                    new SagaEvents.PaymentCancellationRequested(id, paymentId));
            return;
        }
        order.setPaymentRecordId(paymentId);
        order.setPaymentIntentId(gatewayIntentId);
        order.setPaymentClientSecret(clientSecret);
        orderRepository.save(order);
    }

    @Override
    public void paymentIntentFailed(Long id, String reason) {
        CustomerOrder order = orderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order.getStatus() == OrderStatus.PENDING) {
            order.setStatus(OrderStatus.CANCELLED);
            CustomerOrder saved = orderRepository.save(order);
            outboxEvents.publish(EventTopics.ORDER_EVENTS, id, new SagaEvents.OrderCancelled(id, null));
            publishStatusChanged(saved);
        }
    }

    @Override
    public void paymentSucceeded(Long id, Long paymentId) {
        CustomerOrder order = orderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order.getStatus() == OrderStatus.CANCELLED) {
            outboxEvents.publish(EventTopics.PAYMENT_EVENTS, id,
                    new SagaEvents.PaymentCancellationRequested(id, paymentId));
            return;
        }
        if (order.getStatus() == OrderStatus.CONFIRMED && java.util.Objects.equals(order.getPaymentRecordId(), paymentId)) return;
        if (order.getStatus() != OrderStatus.PENDING || !java.util.Objects.equals(order.getPaymentRecordId(), paymentId)) return;
        order.setStatus(OrderStatus.CONFIRMED);
        CustomerOrder saved = orderRepository.save(order);
        cartService.clear(order.getOwnerEmail());
        publishStatusChanged(saved);
    }

    @Override
    public void paymentFailed(Long id, Long paymentId) {
        CustomerOrder order = orderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order.getStatus() != OrderStatus.PENDING || !java.util.Objects.equals(order.getPaymentRecordId(), paymentId)) return;
        order.setStatus(OrderStatus.CANCELLED);
        CustomerOrder saved = orderRepository.save(order);
        publishStatusChanged(saved);
    }

    private void publishStatusChanged(CustomerOrder order) {
        SagaEvents.OrderStatusChanged event =
                new SagaEvents.OrderStatusChanged(order.getId(), order.getStatus().name(), order.getOwnerEmail());
        outboxEvents.publish(EventTopics.ORDER_EVENTS, order.getId(), event);
        applicationEventPublisher.publishEvent(event);
    }

    private Page<CustomerOrder> fetchPageItems(Page<CustomerOrder> page, Pageable pageable) {
        if (page.isEmpty()) {
            return page;
        }
        List<Long> ids = page.getContent().stream().map(CustomerOrder::getId).toList();
        Map<Long, CustomerOrder> ordersWithItems = orderRepository.findAllWithItemsByIdIn(ids).stream()
                .collect(Collectors.toMap(CustomerOrder::getId, Function.identity(), (first, ignored) -> first));
        List<CustomerOrder> orderedContent = ids.stream().map(ordersWithItems::get).toList();
        return new PageImpl<>(orderedContent, pageable, page.getTotalElements());
    }

    private PreparedOrder prepare(OrderCreateRequest request) {
        Map<Long, Integer> quantities = new TreeMap<>();
        for (OrderItemRequest item : request.items()) {
            try {
                quantities.merge(item.productId(), item.quantity(), Math::addExact);
            } catch (ArithmeticException exception) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Requested quantity is too large");
            }
        }
        List<PreparedItem> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            ProductDetails product;
            try {
                product = productCatalogClient.findById(entry.getKey());
            } catch (RestClientResponseException exception) {
                if (exception.getStatusCode().value() == 404) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Unknown product " + entry.getKey());
                }
                throw remoteFailure(exception, "Product lookup failed");
            } catch (RestClientException exception) {
                throw remoteFailure(exception, "Product lookup failed");
            }
            if (product.price() == null || product.price().signum() <= 0 || product.name() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Product service returned invalid data");
            }
            BigDecimal lineTotal = product.price().multiply(BigDecimal.valueOf(entry.getValue()));
            total = total.add(lineTotal);
            items.add(new PreparedItem(entry.getKey(), product.name(), entry.getValue(), product.price()));
        }
        return new PreparedOrder(items, total);
    }

    private List<SagaEvents.LineItem> eventItems(CustomerOrder order) {
        return order.getItems().stream().map(item -> new SagaEvents.LineItem(item.getProductId(), item.getQuantity())).toList();
    }

    private void applyItems(CustomerOrder order, PreparedOrder prepared) {
        for (PreparedItem preparedItem : prepared.items()) {
            OrderItem item = new OrderItem();
            item.setProductId(preparedItem.productId());
            item.setProductName(preparedItem.productName());
            item.setQuantity(preparedItem.quantity());
            item.setUnitPrice(preparedItem.unitPrice());
            order.addItem(item);
        }
        order.setTotalAmount(prepared.total());
    }

    private void requireEditable(CustomerOrder order) {
        if (order.getStatus() != OrderStatus.PENDING && order.getStatus() != OrderStatus.CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only PENDING or CONFIRMED orders can be edited or cancelled");
        }
    }

    private boolean isNext(OrderStatus current, OrderStatus next) {
        return (current == OrderStatus.CONFIRMED && next == OrderStatus.PACKED)
                || (current == OrderStatus.PACKED && next == OrderStatus.SHIPPED)
                || (current == OrderStatus.SHIPPED && next == OrderStatus.DELIVERED);
    }

    private ResponseStatusException remoteFailure(RestClientException exception, String message) {
        if (exception instanceof RestClientResponseException responseException) {
            int status = responseException.getStatusCode().value();
            HttpStatus mapped = status >= 400 && status < 500 ? HttpStatus.valueOf(status)
                    : HttpStatus.SERVICE_UNAVAILABLE;
            return new ResponseStatusException(mapped, message);
        }
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, message);
    }

    private String writeResponse(OrderResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not serialize idempotent order response", exception);
        }
    }

    private OrderResponse readOrderResponse(String responseBody) {
        try {
            return objectMapper.readValue(responseBody, OrderResponse.class);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not read stored idempotent order response", exception);
        }
    }

    private record PreparedItem(Long productId, String productName, int quantity, BigDecimal unitPrice) { }
    private record PreparedOrder(List<PreparedItem> items, BigDecimal total) { }
}
