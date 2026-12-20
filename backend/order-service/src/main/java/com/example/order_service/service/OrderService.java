package com.example.order_service.service;

import com.example.order_service.dto.OrderCreateRequest;
import com.example.order_service.dto.OrderResponse;
import com.example.order_service.dto.SalesReportResponse;
import com.example.order_service.entity.CustomerOrder;
import com.example.order_service.entity.OrderStatus;
import com.example.order_service.idempotency.IdempotencyResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.UUID;

public interface OrderService {
    CustomerOrder create(String ownerEmail, OrderCreateRequest request);
    CustomerOrder create(String ownerEmail, String customerName, OrderCreateRequest request);
    IdempotencyResponse<OrderResponse> createIdempotent(String ownerEmail, OrderCreateRequest request, UUID key);
    IdempotencyResponse<OrderResponse> createIdempotent(String ownerEmail, String customerName,
            OrderCreateRequest request, UUID key);
    Page<CustomerOrder> listMine(String ownerEmail, Pageable pageable);
    CustomerOrder getMine(String ownerEmail, Long id);
    CustomerOrder edit(String ownerEmail, Long id, OrderCreateRequest request);
    CustomerOrder cancel(String ownerEmail, Long id);
    Page<CustomerOrder> listAll(Pageable pageable);
    SalesReportResponse salesReport();
    CustomerOrder updateStatus(Long id, OrderStatus newStatus);
    CustomerOrder updateStatus(Long id, OrderStatus newStatus, String actor);
    /** Cancels any PENDING or CONFIRMED order on an admin's behalf; a paid order is refunded by payment-service. */
    CustomerOrder adminCancel(Long id, String actor);
    void inventoryReserved(Long orderId);
    void inventoryReservationFailed(Long orderId, String reason);
    void paymentIntentCreated(Long orderId, Long paymentId, String idempotencyKey,
            String gatewayIntentId, String clientSecret);
    void paymentIntentCreated(Long orderId, Long paymentId, String idempotencyKey,
            String gatewayIntentId, String clientSecret, String paymentMethod, String provider);
    void paymentIntentFailed(Long orderId, String reason);
    void paymentSucceeded(Long orderId, Long paymentId);
    void paymentSucceeded(Long orderId, Long paymentId, String paymentMethod, java.time.Instant paidAt);
    void paymentFailed(Long orderId, Long paymentId);
    void paymentCancelled(Long orderId, Long paymentId);
    void paymentRefunded(Long orderId, Long paymentId, java.math.BigDecimal amount, java.time.Instant refundedAt);
}
