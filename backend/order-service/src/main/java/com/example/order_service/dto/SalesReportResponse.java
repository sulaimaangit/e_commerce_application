package com.example.order_service.dto;

import java.math.BigDecimal;

public record SalesReportResponse(String currency, long completedOrderCount, BigDecimal grossRevenue,
        long cancelledOrderCount) {
}
