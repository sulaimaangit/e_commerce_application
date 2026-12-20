package com.example.catalog_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.catalog_service.dto.AdjustmentRequest;
import com.example.catalog_service.dto.ThresholdRequest;
import com.example.catalog_service.entity.Brand;
import com.example.catalog_service.entity.Category;
import com.example.catalog_service.entity.Inventory;
import com.example.catalog_service.entity.MovementType;
import com.example.catalog_service.entity.Product;
import com.example.catalog_service.exception.ApiException;
import com.example.catalog_service.outbox.OutboxEventWriter;
import com.example.catalog_service.repository.InventoryMovementRepository;
import com.example.catalog_service.repository.InventoryRepository;
import com.example.catalog_service.repository.ProductRepository;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InventoryAdminServiceTest {
    @Mock EntityManager entityManager;
    @Mock InventoryRepository inventories;
    @Mock ProductRepository products;
    @Mock InventoryMovementRepository movements;
    @Mock InventoryLedger ledger;
    @Mock OutboxEventWriter outboxEvents;
    @InjectMocks InventoryAdminService service;

    private Inventory inventory;

    @BeforeEach
    void stock() {
        // 7 free + 3 reserved = 10 on hand, version 4
        inventory = new Inventory(1L, 7);
        inventory.setReservedQuantity(3);
        inventory.setVersion(4L);
        Product product = new Product();
        product.setId(1L);
        product.setName("Mug");
        product.setSku("RF-000001");
        Brand brand = new Brand();
        brand.setName("Demo");
        Category category = new Category();
        category.setName("Kitchen");
        product.setBrand(brand);
        product.setCategory(category);
        when(products.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(product));
        when(inventories.findByProductId(1L)).thenReturn(Optional.of(inventory));
        when(inventories.findById(1L)).thenReturn(Optional.of(inventory));
        when(movements.findByProductIdOrderByCreatedAtDescIdDesc(eq(1L), any())).thenReturn(List.of());
    }

    private AdjustmentRequest request(MovementType type, int quantity, long version) {
        return new AdjustmentRequest(type, quantity, "Supplier delivery", " note ", version);
    }

    @Test
    void restockAddsToOnHandAndKeepsReservations() {
        service.adjust(1L, request(MovementType.RESTOCK, 5, 4), "ops@rigforge.test");

        assertThat(inventory.getAvailableQuantity()).isEqualTo(12);
        assertThat(inventory.getReservedQuantity()).isEqualTo(3);
        verify(ledger).record(inventory, MovementType.RESTOCK, 5, 0, "Supplier delivery", "note", "ops@rigforge.test", null);
    }

    @Test
    void writeOffRemovesFromOnHandButNeverBelowReserved() {
        service.adjust(1L, request(MovementType.WRITE_OFF, 7, 4), "ops@rigforge.test");
        assertThat(inventory.getAvailableQuantity()).isZero();
        assertThat(inventory.getReservedQuantity()).isEqualTo(3);

        inventory.setVersion(5L);
        assertThatThrownBy(() -> service.adjust(1L, request(MovementType.WRITE_OFF, 1, 5), "ops@rigforge.test"))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.status().value()).isEqualTo(422);
                    assertThat(error.getMessage()).contains("3 units reserved");
                    assertThat(error.fieldErrors()).extracting("field").containsExactly("quantity");
                });
    }

    @Test
    void correctedCountSetsOnHandAndRejectsAnythingBelowReserved() {
        service.adjust(1L, request(MovementType.ADJUSTMENT, 3, 4), "ops@rigforge.test"); // exactly the reserved units
        assertThat(inventory.getAvailableQuantity()).isZero();
        verify(ledger).record(inventory, MovementType.ADJUSTMENT, -7, 0, "Supplier delivery", "note", "ops@rigforge.test", null);

        inventory.setVersion(9L);
        assertThatThrownBy(() -> service.adjust(1L, request(MovementType.ADJUSTMENT, 2, 9), "ops@rigforge.test"))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.status().value()).isEqualTo(422));
        assertThat(inventory.getAvailableQuantity()).isZero();
    }

    @Test
    void aStaleVersionIsRejectedAndNothingIsWritten() {
        assertThatThrownBy(() -> service.adjust(1L, request(MovementType.RESTOCK, 5, 3), "ops@rigforge.test"))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.status().value()).isEqualTo(409);
                    assertThat(error.getMessage()).contains("Reload");
                });
        assertThat(inventory.getAvailableQuantity()).isEqualTo(7);
        verify(ledger, never()).record(any(), any(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(), any(), any(), any(), any());
        verify(outboxEvents, never()).publish(any(), any(), any());
    }

    @Test
    void quantityRulesPerType() {
        assertThatThrownBy(() -> service.adjust(1L, request(MovementType.RESTOCK, 0, 4), "a"))
                .isInstanceOf(ApiException.class).hasMessageContaining("at least 1");
        assertThatThrownBy(() -> service.adjust(1L, request(MovementType.WRITE_OFF, 0, 4), "a"))
                .isInstanceOf(ApiException.class).hasMessageContaining("at least 1");
        assertThatThrownBy(() -> service.adjust(1L, request(MovementType.ADJUSTMENT, 10, 4), "a"))
                .isInstanceOf(ApiException.class).hasMessageContaining("already matches");
        // system movement types cannot be forged through the API
        assertThatThrownBy(() -> service.adjust(1L, request(MovementType.SALE, 1, 4), "a"))
                .isInstanceOf(ApiException.class);
        assertThat(inventory.getAvailableQuantity()).isEqualTo(7);
    }

    @Test
    void anAdjustmentPublishesInventoryAdjustedWithTheActorAndResultingStock() {
        service.adjust(1L, request(MovementType.RESTOCK, 5, 4), "ops@rigforge.test");

        var event = ArgumentCaptor.forClass(Object.class);
        verify(outboxEvents).publish(eq(EventTopics.INVENTORY_EVENTS), eq(1L), event.capture());
        var published = (SagaEvents.InventoryAdjusted) event.getValue();
        assertThat(published.type()).isEqualTo("RESTOCK");
        assertThat(published.onHandDelta()).isEqualTo(5);
        assertThat(published.onHandAfter()).isEqualTo(15);
        assertThat(published.reservedQuantity()).isEqualTo(3);
        assertThat(published.actor()).isEqualTo("ops@rigforge.test");
        assertThat(published.reason()).isEqualTo("Supplier delivery");
    }

    @Test
    void unknownOrDeletedProductsAre404() {
        when(products.findByIdAndDeletedFalse(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.adjust(99L, request(MovementType.RESTOCK, 1, 0), "a"))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.status().value()).isEqualTo(404));
        assertThatThrownBy(() -> service.detail(99L, 10)).isInstanceOf(ApiException.class);
    }

    @Test
    void thresholdChangesAreCheckedAgainstTheVersionOnlyWhenOneIsSent() {
        assertThat(service.updateThreshold(1L, new ThresholdRequest(20, null)).lowStockThreshold()).isEqualTo(20);
        assertThat(inventory.getLowStockThreshold()).isEqualTo(20);
        assertThatThrownBy(() -> service.updateThreshold(1L, new ThresholdRequest(30, 999L)))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.status().value()).isEqualTo(409));
        assertThat(inventory.getLowStockThreshold()).isEqualTo(20);
    }

    @Test
    void stockStatusFollowsAvailableAgainstTheThreshold() {
        assertThat(InventoryAdminService.status(0, 5)).isEqualTo("OUT_OF_STOCK");
        assertThat(InventoryAdminService.status(-2, 5)).isEqualTo("OUT_OF_STOCK");
        assertThat(InventoryAdminService.status(1, 5)).isEqualTo("LOW_STOCK");
        assertThat(InventoryAdminService.status(5, 5)).isEqualTo("LOW_STOCK");
        assertThat(InventoryAdminService.status(6, 5)).isEqualTo("IN_STOCK");
        assertThat(InventoryAdminService.status(1, 0)).isEqualTo("IN_STOCK");
    }
}
