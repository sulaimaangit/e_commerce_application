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
    CustomerOrder applyPaymentResult(Long id, boolean succeeded, Long paymentId);
}
