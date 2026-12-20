package com.example.catalog_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.catalog_service.entity.Inventory;
import com.example.catalog_service.dto.ProductRequest;
import com.example.catalog_service.dto.ProductResponse;
import com.example.catalog_service.entity.InventoryReservation;
import com.example.catalog_service.entity.Product;
import com.example.catalog_service.entity.ReservationStatus;
import com.example.catalog_service.outbox.OutboxEventWriter;
import com.example.catalog_service.repository.CategoryRepository;
import com.example.catalog_service.repository.InventoryRepository;
import com.example.catalog_service.repository.InventoryReservationRepository;
import com.example.catalog_service.repository.ProcessedEventRepository;
import com.example.catalog_service.repository.ProductRepository;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {
    @Mock CategoryRepository categoryRepository;
    @Mock ProductRepository productRepository;
    @Mock InventoryRepository inventoryRepository;
    @Mock InventoryReservationRepository reservationRepository;
    @Mock ProcessedEventRepository processedEvents;
    @Mock OutboxEventWriter outboxEvents;
    @InjectMocks CatalogService catalogService;

    @Test
    void duplicateOrderEventDoesNotReserveStockTwiceOrQueueAnotherResult() {
        Inventory inventory = new Inventory(77L, 10);
        when(processedEvents.markIfNew("order-event-1")).thenReturn(1, 0);
        when(reservationRepository.findAllByOrderIdOrderByProductId(42L)).thenReturn(List.of());
        when(inventoryRepository.findByProductId(77L)).thenReturn(Optional.of(inventory));
        List<SagaEvents.LineItem> items = List.of(new SagaEvents.LineItem(77L, 3));

        catalogService.reserveAndPublish("order-event-1", 42L, items);
        catalogService.reserveAndPublish("order-event-1", 42L, items);

        assertThat(inventory.getAvailableQuantity()).isEqualTo(7);
        assertThat(inventory.getReservedQuantity()).isEqualTo(3);
        verify(outboxEvents, times(1)).publish(EventTopics.INVENTORY_EVENTS, 42L,
                new SagaEvents.InventoryReserved(42L));
        verify(inventoryRepository, times(1)).findByProductId(77L);
        verify(reservationRepository).save(any(InventoryReservation.class));
    }

    @Test
    void cancellationReleasesReservationOnceAndRestoresAvailableStock() {
        Inventory inventory = new Inventory(77L, 7);
        inventory.setReservedQuantity(3);
        InventoryReservation reservation = new InventoryReservation(42L, 77L, 3);
        when(processedEvents.markIfNew("cancel-event-1")).thenReturn(1, 0);
        when(reservationRepository.findAllByOrderIdOrderByProductId(42L)).thenReturn(List.of(reservation));
        when(inventoryRepository.findByProductId(77L)).thenReturn(Optional.of(inventory));

        catalogService.releaseReservation("cancel-event-1", 42L);
        catalogService.releaseReservation("cancel-event-1", 42L);

        assertThat(inventory.getAvailableQuantity()).isEqualTo(10);
        assertThat(inventory.getReservedQuantity()).isZero();
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.RELEASED);
        verify(inventoryRepository, times(1)).findByProductId(77L);
    }

    @Test
    void updateChangesProductDetailsAndSetsAvailableStockWithoutTouchingReservedUnits() {
        Product product = product(5L);
        Inventory inventory = new Inventory(5L, 4);
        inventory.setReservedQuantity(2);
        when(productRepository.findByIdAndDeletedFalse(5L)).thenReturn(Optional.of(product));
        when(inventoryRepository.findByProductId(5L)).thenReturn(Optional.of(inventory));
        when(productRepository.save(product)).thenReturn(product);

        ProductResponse response = catalogService.updateProduct(5L, new ProductRequest("  New mug ", "desc",
                new BigDecimal("19.99"), 30, " Acme ", "Kitchen", null, null));

        assertThat(response.name()).isEqualTo("New mug");
        assertThat(response.brand()).isEqualTo("Acme");
        assertThat(response.price()).isEqualByComparingTo("19.99");
        assertThat(response.stockQuantity()).isEqualTo(30);
        assertThat(inventory.getAvailableQuantity()).isEqualTo(30);
        assertThat(inventory.getReservedQuantity()).isEqualTo(2);
    }

    @Test
    void updatingOrDeletingAMissingOrAlreadyDeletedProductIsNotFound() {
        when(productRepository.findByIdAndDeletedFalse(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> catalogService.updateProduct(9L, new ProductRequest("n", null,
                BigDecimal.ONE, 1, "b", "c", null, null))).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
        assertThatThrownBy(() -> catalogService.deleteProduct(9L)).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
    }

    @Test
    void deleteIsSoftSoInventoryAndReservationsSurvive() {
        Product product = product(5L);
        when(productRepository.findByIdAndDeletedFalse(5L)).thenReturn(Optional.of(product));

        catalogService.deleteProduct(5L);

        assertThat(product.isDeleted()).isTrue();
        verify(productRepository).save(product);
        verify(productRepository, times(0)).delete(any(Product.class));
        verify(inventoryRepository, times(0)).delete(any(Inventory.class));
    }

    @Test
    void newReservationForADeletedProductIsRejectedButExistingOnesCanStillBeReleased() {
        Product deleted = product(77L);
        deleted.setDeleted(true);
        Inventory inventory = new Inventory(77L, 10);
        when(processedEvents.markIfNew("order-event-9")).thenReturn(1);
        when(reservationRepository.findAllByOrderIdOrderByProductId(50L)).thenReturn(List.of());
        when(inventoryRepository.findByProductId(77L)).thenReturn(Optional.of(inventory));
        when(productRepository.findAllById(any())).thenReturn(List.of(deleted));

        catalogService.reserveAndPublish("order-event-9", 50L, List.of(new SagaEvents.LineItem(77L, 1)));

        assertThat(inventory.getAvailableQuantity()).isEqualTo(10);
        assertThat(inventory.getReservedQuantity()).isZero();
        verify(outboxEvents).publish(EventTopics.INVENTORY_EVENTS, 50L,
                new SagaEvents.InventoryReservationFailed(50L, "Product is no longer available"));
    }

    private static Product product(Long id) {
        Product product = new Product();
        product.setId(id);
        product.setName("Mug");
        product.setPrice(new BigDecimal("10.00"));
        product.setBrand("Demo");
        product.setCategory("Kitchen");
        return product;
    }
}
