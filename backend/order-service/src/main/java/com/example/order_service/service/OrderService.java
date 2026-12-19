package com.example.order_service.service;

import com.example.order_service.dto.OrderCreateRequest;
import com.example.order_service.entity.CustomerOrder;
import com.example.order_service.entity.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface OrderService {
    CustomerOrder create(String ownerEmail, OrderCreateRequest request);
    Page<CustomerOrder> listMine(String ownerEmail, Pageable pageable);
    CustomerOrder getMine(String ownerEmail, Long id);
    CustomerOrder edit(String ownerEmail, Long id, OrderCreateRequest request);
    CustomerOrder cancel(String ownerEmail, Long id);
    Page<CustomerOrder> listAll(Pageable pageable);
    CustomerOrder updateStatus(Long id, OrderStatus newStatus);
    void inventoryReserved(Long orderId);
    void inventoryReservationFailed(Long orderId, String reason);
    void paymentIntentCreated(Long orderId, Long paymentId, String idempotencyKey,
            String gatewayIntentId, String clientSecret);
    void paymentIntentFailed(Long orderId, String reason);
    void paymentSucceeded(Long orderId, Long paymentId);
    void paymentFailed(Long orderId, Long paymentId);
}
