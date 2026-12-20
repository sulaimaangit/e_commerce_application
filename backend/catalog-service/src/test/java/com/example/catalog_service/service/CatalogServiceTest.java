package com.example.catalog_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.catalog_service.entity.Brand;
import com.example.catalog_service.entity.Category;
import com.example.catalog_service.entity.Inventory;
import com.example.catalog_service.dto.ProductRequest;
import com.example.catalog_service.dto.ProductResponse;
import com.example.catalog_service.entity.InventoryReservation;
import com.example.catalog_service.entity.Product;
import com.example.catalog_service.entity.ReservationStatus;
import com.example.catalog_service.entity.Subcategory;
import com.example.catalog_service.exception.ApiException;
import com.example.catalog_service.repository.BrandRepository;
import com.example.catalog_service.repository.SubcategoryRepository;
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
    @Mock BrandRepository brandRepository;
    @Mock SubcategoryRepository subcategoryRepository;
    @Mock ProductRepository productRepository;
    @Mock InventoryRepository inventoryRepository;
    @Mock InventoryReservationRepository reservationRepository;
    @Mock ProcessedEventRepository processedEvents;
    @Mock OutboxEventWriter outboxEvents;
    @Mock InventoryLedger ledger;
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
        Brand acme = brand(2L, "Acme", true);
        when(productRepository.findByIdAndDeletedFalse(5L)).thenReturn(Optional.of(product));
        when(inventoryRepository.findByProductId(5L)).thenReturn(Optional.of(inventory));
        when(productRepository.save(product)).thenReturn(product);
        when(brandRepository.findById(2L)).thenReturn(Optional.of(acme));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(product.getCategory()));

        ProductResponse response = catalogService.updateProduct(5L, new ProductRequest("  New mug ", "desc",
                new BigDecimal("19.99"), 30, 2L, 1L, null, null));

        assertThat(response.name()).isEqualTo("New mug");
        assertThat(response.brand()).isEqualTo("Acme");
        assertThat(response.brandId()).isEqualTo(2L);
        assertThat(response.price()).isEqualByComparingTo("19.99");
        assertThat(response.stockQuantity()).isEqualTo(30);
        assertThat(inventory.getAvailableQuantity()).isEqualTo(30);
        assertThat(inventory.getReservedQuantity()).isEqualTo(2);
    }

    @Test
    void updatingOrDeletingAMissingOrAlreadyDeletedProductIsNotFound() {
        when(productRepository.findByIdAndDeletedFalse(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> catalogService.updateProduct(9L, new ProductRequest("n", null,
                BigDecimal.ONE, 1, 1L, 1L, null, null))).isInstanceOf(ResponseStatusException.class)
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
        product.setBrand(brand(1L, "Demo", true));
        product.setCategory(category(1L, "Kitchen", true));
        return product;
    }

    private static Brand brand(Long id, String name, boolean active) {
        Brand brand = new Brand();
        brand.setId(id);
        brand.setName(name);
        brand.setActive(active);
        return brand;
    }

    private static Category category(Long id, String name, boolean active) {
        Category category = new Category();
        category.setId(id);
        category.setName(name);
        category.setActive(active);
        return category;
    }

    private static Subcategory subcategory(Long id, Category category, boolean active) {
        Subcategory subcategory = new Subcategory();
        subcategory.setId(id);
        subcategory.setCategory(category);
        subcategory.setName("Sub " + id);
        subcategory.setActive(active);
        return subcategory;
    }

    private ProductRequest request(Long brandId, Long categoryId, Long subcategoryId) {
        return new ProductRequest("Mug", null, BigDecimal.TEN, 1, brandId, categoryId, subcategoryId, null);
    }

    private void stubReferences(Brand brand, Category category) {
        when(brandRepository.findById(brand.getId())).thenReturn(Optional.of(brand));
        when(categoryRepository.findById(category.getId())).thenReturn(Optional.of(category));
    }

    @Test
    void subcategoryFromAnotherCategoryIsRejectedOnCreate() {
        Category cpu = category(10L, "CPU", true);
        Category ram = category(20L, "RAM", true);
        stubReferences(brand(1L, "Intel", true), cpu);
        when(subcategoryRepository.findById(7L)).thenReturn(Optional.of(subcategory(7L, ram, true)));

        assertThatThrownBy(() -> catalogService.createProduct(request(1L, 10L, 7L)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.status().value()).isEqualTo(400);
                    assertThat(error.fieldErrors()).extracting("field").containsExactly("subcategoryId");
                });
        verify(productRepository, times(0)).saveAndFlush(any(Product.class));
    }

    @Test
    void subcategoryOfTheSelectedCategoryIsAccepted() {
        Category ram = category(20L, "RAM", true);
        stubReferences(brand(1L, "Kingston", true), ram);
        when(subcategoryRepository.findById(7L)).thenReturn(Optional.of(subcategory(7L, ram, true)));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(call -> {
            Product saved = call.getArgument(0);
            saved.setId(99L);
            return saved;
        });

        ProductResponse response = catalogService.createProduct(request(1L, 20L, 7L));

        assertThat(response.subcategoryId()).isEqualTo(7L);
        assertThat(response.category()).isEqualTo("RAM");
    }

    @Test
    void unknownInactiveOrMissingReferencesAreFieldErrors() {
        when(brandRepository.findById(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> catalogService.createProduct(request(404L, 1L, null)))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.fieldErrors()).extracting("field").containsExactly("brandId"));

        when(brandRepository.findById(1L)).thenReturn(Optional.of(brand(1L, "Old", false)));
        assertThatThrownBy(() -> catalogService.createProduct(request(1L, 1L, null)))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.fieldErrors()).extracting("field").containsExactly("brandId"));
    }

    @Test
    void anInactiveBrandAlreadyOnTheProductCanStayOnEdit() {
        Product product = product(5L);
        Brand retired = brand(1L, "Demo", false);
        product.setBrand(retired);
        Inventory inventory = new Inventory(5L, 4);
        when(productRepository.findByIdAndDeletedFalse(5L)).thenReturn(Optional.of(product));
        when(inventoryRepository.findByProductId(5L)).thenReturn(Optional.of(inventory));
        when(productRepository.save(product)).thenReturn(product);
        stubReferences(retired, product.getCategory());

        ProductResponse response = catalogService.updateProduct(5L, request(1L, 1L, null));

        assertThat(response.brandId()).isEqualTo(1L);
    }
}
