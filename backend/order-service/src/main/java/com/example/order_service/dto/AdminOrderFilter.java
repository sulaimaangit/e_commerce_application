package com.example.order_service.dto;

import com.example.order_service.entity.OrderStatus;
import com.example.order_service.entity.PaymentMethod;
import java.time.LocalDate;

/** Admin order list filters; every field is optional. Dates are inclusive and read in Asia/Kolkata. */
public record AdminOrderFilter(OrderStatus status, PaymentMethod paymentMethod, String paymentStatus,
                               LocalDate from, LocalDate to, String query) { }
