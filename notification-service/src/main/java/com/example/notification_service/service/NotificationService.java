package com.example.notification_service.service;

import com.example.ecommerce.events.SagaEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class NotificationService {
    private final EmailSender emailSender;

    public void orderStatusChanged(SagaEvents.OrderStatusChanged event) {
        if (event.ownerEmail() == null || event.ownerEmail().isBlank()) return;
        emailSender.send(event.ownerEmail(), "Order " + event.orderId() + " is " + event.status(),
                "Your order status changed to " + event.status() + ".");
    }
}
