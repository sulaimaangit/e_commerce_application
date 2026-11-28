package com.example.notification_service.controller;

import com.example.notification_service.dto.NotificationCapabilitiesResponse;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    @GetMapping("/capabilities")
    public NotificationCapabilitiesResponse capabilities() {
        return new NotificationCapabilitiesResponse("logger (development)",
                List.of("order status changes: CONFIRMED, PACKED, SHIPPED, DELIVERED, CANCELLED"));
    }
}
