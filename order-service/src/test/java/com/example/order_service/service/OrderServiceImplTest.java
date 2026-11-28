package com.example.order_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.order_service.client.InventoryClient;
import com.example.order_service.client.InventoryOperationResponse;
import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.ProductDetails;
import com.example.order_service.dto.OrderCreateRequest;
import com.example.order_service.dto.OrderItemRequest;
import com.example.order_service.entity.CustomerOrder;
import com.example.order_service.entity.OrderStatus;
import com.example.order_service.repository.OrderRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {
    @Mock OrderRepository orderRepository;
    @Mock ProductCatalogClient productCatalogClient;
    @Mock InventoryClient inventoryClient;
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
        when(inventoryClient.reserve(any())).thenReturn(new InventoryOperationResponse(12L, "RESERVED"));

        CustomerOrder order = orderService.create("buyer@example.com",
                new OrderCreateRequest(List.of(new OrderItemRequest(77L, 2))));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.getTotalAmount()).isEqualByComparingTo("16.50");
        assertThat(order.getItems().getFirst().getUnitPrice()).isEqualByComparingTo("8.25");
        ArgumentCaptor<com.example.order_service.client.InventoryReservationRequest> request =
                ArgumentCaptor.forClass(com.example.order_service.client.InventoryReservationRequest.class);
        verify(inventoryClient).reserve(request.capture());
        assertThat(request.getValue().items().getFirst().quantity()).isEqualTo(2);
    }
}
