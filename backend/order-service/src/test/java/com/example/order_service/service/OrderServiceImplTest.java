package com.example.order_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.ProductDetails;
import com.example.order_service.dto.OrderCreateRequest;
import com.example.order_service.dto.OrderItemRequest;
import com.example.order_service.dto.SalesReportResponse;
import com.example.order_service.entity.CustomerOrder;
import com.example.order_service.entity.OrderStatus;
import com.example.order_service.entity.PaymentMethod;
import com.example.ecommerce.events.SagaEvents;
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.cart.service.CartService;
import com.example.order_service.outbox.OutboxEventWriter;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {
    @Mock OrderRepository orderRepository;
    @Mock ProductCatalogClient productCatalogClient;
    @Mock OutboxEventWriter outboxEvents;
    @Mock CartService cartService;
    @Mock ApplicationEventPublisher applicationEventPublisher;
    @InjectMocks OrderServiceImpl orderService;

    @Test
    void orderUsesCatalogPriceAndReservesTheRequestedQuantity() {
        when(productCatalogClient.findById(77L)).thenReturn(new ProductDetails(77L, "Book", "Description",
                new BigDecimal("8.25"), 10, "Publisher", "Books", "Fiction", null));
        when(orderRepository.saveAndFlush(any(CustomerOrder.class))).thenAnswer(call -> {
            CustomerOrder order = call.getArgument(0);
            order.setId(12L);
            return order;
        });
        when(orderRepository.save(any(CustomerOrder.class))).thenAnswer(call -> call.getArgument(0));

        CustomerOrder order = orderService.create("buyer@example.com",
                new OrderCreateRequest(List.of(new OrderItemRequest(77L, 2))));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.getTotalAmount()).isEqualByComparingTo("16.50");
        assertThat(order.getItems().getFirst().getUnitPrice()).isEqualByComparingTo("8.25");
        assertThat(order.getPaymentAttemptKey()).isEqualTo("order-12-attempt-1");
        verify(outboxEvents).publish(any(), any(), any());
    }

    private CustomerOrder pending(PaymentMethod method) {
        CustomerOrder order = new CustomerOrder();
        order.setId(40L);
        order.setOwnerEmail("buyer@example.com");
        order.setStatus(OrderStatus.PENDING);
        order.setPaymentMethod(method);
        order.setTotalAmount(new BigDecimal("999.00"));
        order.setPaymentAttemptKey("order-40-attempt-1");
        when(orderRepository.findWithItemsById(40L)).thenReturn(Optional.of(order));
        // the online-payment path does not save the order
        lenient().when(orderRepository.save(any(CustomerOrder.class))).thenAnswer(call -> call.getArgument(0));
        return order;
    }

    @Test
    void cashOnDeliveryIsConfirmedOnceStockIsReservedWithoutAnOnlinePayment() {
        CustomerOrder order = pending(PaymentMethod.CASH_ON_DELIVERY);

        orderService.inventoryReserved(40L);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.getPaymentStatus()).isNull();
        verify(cartService).clear("buyer@example.com");
        ArgumentCaptor<Object> events = ArgumentCaptor.forClass(Object.class);
        verify(outboxEvents).publish(any(), any(), events.capture());
        assertThat(events.getValue()).isInstanceOf(SagaEvents.OrderStatusChanged.class);
    }

    @Test
    void onlinePaymentsStillWaitForThePaymentAfterReservation() {
        CustomerOrder order = pending(PaymentMethod.UPI);

        orderService.inventoryReserved(40L);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
        verify(cartService, never()).clear(any());
        ArgumentCaptor<Object> events = ArgumentCaptor.forClass(Object.class);
        verify(outboxEvents).publish(any(), any(), events.capture());
        assertThat(events.getValue()).isInstanceOf(SagaEvents.PaymentIntentRequested.class);
    }

    @Test
    void deliveringACashOnDeliveryOrderMarksItPaid() {
        CustomerOrder order = pending(PaymentMethod.CASH_ON_DELIVERY);
        order.setStatus(OrderStatus.SHIPPED);

        orderService.updateStatus(40L, OrderStatus.DELIVERED, "admin@example.com");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(order.getPaymentStatus()).isEqualTo("SUCCEEDED");
        assertThat(order.getPaidAt()).isNotNull();
    }

    @Test
    void salesReportCountsCompletedOrdersAndExcludesCancelledRevenue() {
        List<OrderStatus> completedStatuses = List.of(OrderStatus.CONFIRMED, OrderStatus.PACKED,
                OrderStatus.SHIPPED, OrderStatus.DELIVERED);
        when(orderRepository.countByStatusIn(completedStatuses)).thenReturn(2L);
        when(orderRepository.sumTotalAmountByStatusIn(completedStatuses)).thenReturn(new BigDecimal("125.50"));
        when(orderRepository.countByStatus(OrderStatus.CANCELLED)).thenReturn(1L);

        SalesReportResponse report = orderService.salesReport();

        assertThat(report.currency()).isEqualTo("INR");
        assertThat(report.completedOrderCount()).isEqualTo(2);
        assertThat(report.grossRevenue()).isEqualByComparingTo("125.50");
        assertThat(report.cancelledOrderCount()).isEqualTo(1);
    }
}
