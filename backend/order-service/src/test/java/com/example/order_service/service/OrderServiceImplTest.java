package com.example.order_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.ProductDetails;
import com.example.order_service.dto.OrderCreateRequest;
import com.example.order_service.dto.OrderItemRequest;
import com.example.order_service.dto.SalesReportResponse;
import com.example.order_service.entity.CustomerOrder;
import com.example.order_service.entity.OrderStatus;
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.cart.service.CartService;
import com.example.order_service.outbox.OutboxEventWriter;
import java.math.BigDecimal;
import java.util.List;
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
