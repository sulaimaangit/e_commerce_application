package com.example.catalog_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.catalog_service.entity.Inventory;
import com.example.catalog_service.outbox.OutboxEventWriter;
import com.example.catalog_service.repository.CategoryRepository;
import com.example.catalog_service.repository.InventoryRepository;
import com.example.catalog_service.repository.ProcessedEventRepository;
import com.example.catalog_service.repository.ProductRepository;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {
    @Mock CategoryRepository categoryRepository;
    @Mock ProductRepository productRepository;
    @Mock InventoryRepository inventoryRepository;
    @Mock ProcessedEventRepository processedEvents;
    @Mock OutboxEventWriter outboxEvents;
    @InjectMocks CatalogService catalogService;

    @Test
    void duplicateOrderEventDoesNotReserveStockTwiceOrQueueAnotherResult() {
        Inventory inventory = new Inventory(77L, 10);
        when(processedEvents.markIfNew("order-event-1")).thenReturn(1, 0);
        when(inventoryRepository.findById(77L)).thenReturn(Optional.of(inventory));
        List<SagaEvents.LineItem> items = List.of(new SagaEvents.LineItem(77L, 3));

        catalogService.reserveAndPublish("order-event-1", 42L, items);
        catalogService.reserveAndPublish("order-event-1", 42L, items);

        assertThat(inventory.getAvailableQuantity()).isEqualTo(7);
        assertThat(inventory.getReservedQuantity()).isEqualTo(3);
        verify(outboxEvents, times(1)).publish(EventTopics.INVENTORY_EVENTS, 42L,
                new SagaEvents.InventoryReserved(42L));
        verify(inventoryRepository, times(1)).findById(77L);
    }
}
