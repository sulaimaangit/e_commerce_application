package com.example.order_service.controller;

import com.example.order_service.dto.AdminOrderDetail;
import com.example.order_service.dto.AdminOrderFilter;
import com.example.order_service.dto.AdminOrderPage;
import com.example.order_service.dto.OrderResponse;
import com.example.order_service.dto.OrderStatusUpdateRequest;
import com.example.order_service.entity.OrderStatus;
import com.example.order_service.entity.PaymentMethod;
import com.example.order_service.service.AdminOrderService;
import com.example.order_service.service.OrderService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.time.LocalDate;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/orders")
@RequiredArgsConstructor
public class AdminOrderController {
    private final OrderService orderService;
    private final AdminOrderService adminOrders;

    /**
     * Filters: status, paymentMethod, paymentStatus, from/to (yyyy-MM-dd, Asia/Kolkata, inclusive) and q
     * (order number or customer email/name). sort: created_desc (default), created_asc, total_desc, total_asc.
     */
    @GetMapping
    public AdminOrderPage list(@RequestParam(required = false) String status,
            @RequestParam(required = false) String paymentMethod,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        var filter = new AdminOrderFilter(parse(OrderStatus.class, status, "status"),
                parse(PaymentMethod.class, paymentMethod, "paymentMethod"), paymentStatus, from, to, q);
        return adminOrders.search(filter, sort, page, size);
    }

    @GetMapping("/{id}")
    public AdminOrderDetail detail(@PathVariable Long id) {
        return adminOrders.detail(id);
    }

    @PatchMapping("/{id}/status")
    public OrderResponse updateStatus(@PathVariable Long id, @Valid @RequestBody OrderStatusUpdateRequest request,
            Principal admin) {
        return OrderResponse.from(orderService.updateStatus(id, request.status(), admin.getName()));
    }

    @PostMapping("/{id}/cancel")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.OK)
    public OrderResponse cancel(@PathVariable Long id, Principal admin) {
        return OrderResponse.from(orderService.adminCancel(id, admin.getName()));
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value, String name) {
        if (value == null || value.isBlank()) return null;
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown " + name + " '" + value + "'");
        }
    }
}
