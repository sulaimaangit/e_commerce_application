package com.example.order_service.dto;

import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;

/** {@code statusCounts} ignore the status filter so the tabs keep showing every status's size. */
public record AdminOrderPage(List<AdminOrderSummary> content, int page, int size, long totalElements,
        int totalPages, Map<String, Long> statusCounts) {
    public static AdminOrderPage from(Page<AdminOrderSummary> page, Map<String, Long> statusCounts) {
        return new AdminOrderPage(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(),
                page.getTotalPages(), statusCounts);
    }
}
