package com.example.order_service.service;

import com.example.order_service.dto.AdminOrderFilter;
import com.example.order_service.entity.CustomerOrder;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.data.jpa.domain.Specification;

final class AdminOrderSpecifications {
    static final ZoneId STORE_ZONE = ZoneId.of("Asia/Kolkata");
    /** "RF-000123", "rf123", "#123" and "123" all mean order 123. */
    private static final Pattern ORDER_NUMBER = Pattern.compile("^(?:rf-?|#)?0*(\\d{1,18})$", Pattern.CASE_INSENSITIVE);

    private AdminOrderSpecifications() { }

    static Specification<CustomerOrder> of(AdminOrderFilter filter, boolean ignoreStatus) {
        return (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (!ignoreStatus && filter.status() != null) all.add(cb.equal(root.get("status"), filter.status()));
            if (filter.paymentMethod() != null) all.add(cb.equal(root.get("paymentMethod"), filter.paymentMethod()));
            if (filter.paymentStatus() != null && !filter.paymentStatus().isBlank()) {
                all.add(cb.equal(root.get("paymentStatus"), filter.paymentStatus().trim().toUpperCase(Locale.ROOT)));
            }
            LocalDate from = filter.from();
            LocalDate to = filter.to();
            if (from != null) {
                all.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from.atStartOfDay(STORE_ZONE).toInstant()));
            }
            if (to != null) {
                all.add(cb.lessThan(root.get("createdAt"), to.plusDays(1).atStartOfDay(STORE_ZONE).toInstant()));
            }
            String text = filter.query() == null ? "" : filter.query().trim();
            if (!text.isEmpty()) {
                String like = "%" + escape(text.toLowerCase(Locale.ROOT)) + "%";
                Predicate byEmail = cb.like(cb.lower(root.get("ownerEmail")), like, '\\');
                Predicate byName = cb.like(cb.lower(cb.coalesce(root.<String>get("customerName"), "")), like, '\\');
                Matcher number = ORDER_NUMBER.matcher(text);
                if (number.matches()) {
                    all.add(cb.or(cb.equal(root.get("id"), Long.parseLong(number.group(1))), byEmail, byName));
                } else {
                    all.add(cb.or(byEmail, byName));
                }
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
