package com.example.order_service.service;

import com.example.order_service.client.InventoryClient;
import com.example.order_service.client.InventoryReservationLine;
import com.example.order_service.client.InventoryReservationRequest;
import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.ProductDetails;
import com.example.order_service.client.PaymentClient;
import com.example.order_service.client.PaymentIntentRequest;
import com.example.order_service.dto.OrderCreateRequest;
import com.example.order_service.dto.OrderItemRequest;
import com.example.order_service.entity.CustomerOrder;
import com.example.order_service.entity.OrderItem;
import com.example.order_service.entity.OrderStatus;
import com.example.order_service.repository.OrderRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {
    private final OrderRepository orderRepository;
    private final ProductCatalogClient productCatalogClient;
    private final InventoryClient inventoryClient;
    private final PaymentClient paymentClient;

    @Override
    public CustomerOrder create(String ownerEmail, OrderCreateRequest request) {
        PreparedOrder prepared = prepare(request);
        CustomerOrder order = new CustomerOrder();
        order.setOwnerEmail(ownerEmail);
        order.setStatus(OrderStatus.PENDING);
        applyItems(order, prepared);
        CustomerOrder saved = orderRepository.saveAndFlush(order);
        try {
            inventoryClient.reserve(reservationRequest(saved.getId(), prepared));
            var payment = paymentClient.createIntent(new PaymentIntentRequest(saved.getId(), ownerEmail,
                    saved.getTotalAmount(), "USD", "order-" + saved.getId() + "-attempt-1"));
            saved.setPaymentIntentId(payment.gatewayIntentId());
            saved.setPaymentClientSecret(payment.clientSecret());
            saved.setPaymentRecordId(payment.id());
            return orderRepository.save(saved);
        } catch (RestClientException exception) {
            try { inventoryClient.release(saved.getId()); } catch (RestClientException ignored) { }
            saved.setStatus(OrderStatus.CANCELLED);
            orderRepository.save(saved);
            throw remoteFailure(exception, "Inventory reservation or payment intent creation failed");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CustomerOrder> listMine(String ownerEmail, Pageable pageable) {
        return orderRepository.findAllByOwnerEmailOrderByCreatedAtDesc(ownerEmail, pageable);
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
        boolean previouslyConfirmed = order.getStatus() == OrderStatus.CONFIRMED;
        if (previouslyConfirmed) paymentClient.refund(order.getId());
        else if (order.getPaymentRecordId() != null) paymentClient.cancel(order.getPaymentRecordId());
        try {
            inventoryClient.reserve(reservationRequest(order.getId(), prepared));
        } catch (RestClientException exception) {
            throw remoteFailure(exception, "Inventory reservation update failed");
        }
        order.getItems().clear();
        applyItems(order, prepared);
        order.setTotalAmount(prepared.total());
        if (previouslyConfirmed) order.setStatus(OrderStatus.PENDING);
        order.setPaymentIntentId(null);
        order.setPaymentClientSecret(null);
        order.setPaymentRecordId(null);
        CustomerOrder saved = orderRepository.saveAndFlush(order);
        try {
            String idempotencyKey = "order-" + id + "-edit-" + saved.getUpdatedAt().toEpochMilli();
            var payment = paymentClient.createIntent(new PaymentIntentRequest(id, ownerEmail, saved.getTotalAmount(),
                    "USD", idempotencyKey));
            saved.setPaymentIntentId(payment.gatewayIntentId());
            saved.setPaymentClientSecret(payment.clientSecret());
            saved.setPaymentRecordId(payment.id());
            return orderRepository.save(saved);
        } catch (RestClientException exception) {
            try { inventoryClient.release(id); } catch (RestClientException ignored) { }
            saved.setStatus(OrderStatus.CANCELLED);
            orderRepository.save(saved);
            throw remoteFailure(exception, "Payment intent update failed");
        }
    }

    @Override
    public CustomerOrder cancel(String ownerEmail, Long id) {
        CustomerOrder order = getMine(ownerEmail, id);
        requireEditable(order);
        try {
            if (order.getStatus() == OrderStatus.CONFIRMED) paymentClient.refund(order.getId());
            else if (order.getPaymentRecordId() != null) paymentClient.cancel(order.getPaymentRecordId());
            inventoryClient.release(order.getId());
        } catch (RestClientException exception) {
            throw remoteFailure(exception, "Inventory release failed");
        }
        order.setStatus(OrderStatus.CANCELLED);
        return orderRepository.save(order);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CustomerOrder> listAll(Pageable pageable) {
        return orderRepository.findAllByOrderByCreatedAtDesc(pageable);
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
        return orderRepository.save(order);
    }

    @Override
    public CustomerOrder applyPaymentResult(Long id, boolean succeeded, Long paymentId) {
        CustomerOrder order = orderRepository.findWithItemsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (succeeded && order.getStatus() == OrderStatus.CONFIRMED) return order;
        if (!succeeded && order.getStatus() == OrderStatus.CANCELLED) return order;
        if (order.getStatus() != OrderStatus.PENDING || !java.util.Objects.equals(order.getPaymentRecordId(), paymentId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment result does not match a pending order");
        }
        try {
            if (succeeded) inventoryClient.commit(id);
            else inventoryClient.release(id);
        } catch (RestClientException exception) {
            throw remoteFailure(exception, "Inventory payment settlement failed");
        }
        order.setStatus(succeeded ? OrderStatus.CONFIRMED : OrderStatus.CANCELLED);
        return orderRepository.save(order);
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

    private InventoryReservationRequest reservationRequest(Long orderId, PreparedOrder prepared) {
        return new InventoryReservationRequest(orderId, prepared.items().stream()
                .map(item -> new InventoryReservationLine(item.productId(), item.quantity())).toList());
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

    private record PreparedItem(Long productId, String productName, int quantity, BigDecimal unitPrice) { }
    private record PreparedOrder(List<PreparedItem> items, BigDecimal total) { }
}
