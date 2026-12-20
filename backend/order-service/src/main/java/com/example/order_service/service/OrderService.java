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
    IdempotencyResponse<OrderResponse> createIdempotent(String ownerEmail, OrderCreateRequest request, UUID key);
    Page<CustomerOrder> listMine(String ownerEmail, Pageable pageable);
    CustomerOrder getMine(String ownerEmail, Long id);
    CustomerOrder edit(String ownerEmail, Long id, OrderCreateRequest request);
    CustomerOrder cancel(String ownerEmail, Long id);
    Page<CustomerOrder> listAll(Pageable pageable);
    SalesReportResponse salesReport();
    CustomerOrder updateStatus(Long id, OrderStatus newStatus);
    void inventoryReserved(Long orderId);
    void inventoryReservationFailed(Long orderId, String reason);
    void paymentIntentCreated(Long orderId, Long paymentId, String idempotencyKey,
            String gatewayIntentId, String clientSecret);
    void paymentIntentFailed(Long orderId, String reason);
    void paymentSucceeded(Long orderId, Long paymentId);
    void paymentFailed(Long orderId, Long paymentId);
}
