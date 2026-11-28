package com.example.notification_service.service;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;

import com.example.ecommerce.events.SagaEvents;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NotificationServiceTest {
    private EmailSender emailSender;
    private NotificationService service;

    @BeforeEach
    void setUp() {
        emailSender = mock(EmailSender.class);
        service = new NotificationService(emailSender);
    }

    @Test
    void sendsOrderStatusEmailToOwner() {
        service.orderStatusChanged(new SagaEvents.OrderStatusChanged(123L, "SHIPPED", "buyer@example.com"));

        verify(emailSender).send("buyer@example.com", "Order 123 is SHIPPED",
                "Your order status changed to SHIPPED.");
    }

    @Test
    void ignoresLegacyEventsWithoutRecipient() {
        service.orderStatusChanged(new SagaEvents.OrderStatusChanged(123L, "SHIPPED"));

        verifyNoInteractions(emailSender);
    }
}
