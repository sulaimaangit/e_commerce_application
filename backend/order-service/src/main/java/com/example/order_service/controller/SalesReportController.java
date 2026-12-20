package com.example.order_service.controller;

import com.example.order_service.dto.SalesReportResponse;
import com.example.order_service.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sales")
@RequiredArgsConstructor
public class SalesReportController {
    private final OrderService orderService;

    @GetMapping
    public SalesReportResponse report() {
        return orderService.salesReport();
    }
}
