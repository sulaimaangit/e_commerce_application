package com.example.catalog_service.service;

import com.example.catalog_service.dto.ProductRequest;
import com.example.catalog_service.dto.ProductResponse;
import com.example.catalog_service.dto.StockResponse;
import com.example.catalog_service.entity.Brand;
import com.example.catalog_service.entity.Category;
import com.example.catalog_service.entity.Inventory;
import com.example.catalog_service.entity.InventoryReservation;
import com.example.catalog_service.entity.MovementType;
import com.example.catalog_service.entity.Product;
import com.example.catalog_service.entity.ProductSpec;
import com.example.catalog_service.entity.ReservationStatus;
import com.example.catalog_service.entity.Subcategory;
import com.example.catalog_service.exception.ApiException;
import com.example.catalog_service.repository.BrandRepository;
import com.example.catalog_service.repository.CategoryRepository;
import com.example.catalog_service.repository.InventoryRepository;
import com.example.catalog_service.repository.InventoryReservationRepository;
import com.example.catalog_service.repository.ProcessedEventRepository;
import com.example.catalog_service.repository.ProductRepository;
import com.example.catalog_service.repository.SubcategoryRepository;
import com.example.catalog_service.outbox.OutboxEventWriter;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class CatalogService {
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;
    private final SubcategoryRepository subcategoryRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryReservationRepository reservationRepository;
    private final ProcessedEventRepository processedEvents;
    private final OutboxEventWriter outboxEvents;
    private final InventoryLedger ledger;

    @Transactional
    public ProductResponse createProduct(ProductRequest request) {
        Product product = new Product();
        apply(product, request, null);
        product.setSku("NEW-" + UUID.randomUUID());
        Product saved = productRepository.saveAndFlush(product);
        saved.setSku("RF-%06d".formatted(saved.getId()));
        Inventory inventory = new Inventory(saved.getId(), request.stockQuantity());
        inventoryRepository.save(inventory);
        ledger.record(inventory, MovementType.INITIAL, request.stockQuantity(), 0, "Product created", null,
                InventoryLedger.currentActor(), null);
        return ProductResponse.detailed(saved, request.stockQuantity());
    }

    @Transactional(readOnly = true)
    public ProductResponse findProduct(Long id) {
        Product product = productRepository.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        return ProductResponse.detailed(product, inventory(id).getAvailableQuantity());
    }

    /** Updates the product details and sets the sellable stock; units reserved by open orders are untouched. */
    @Transactional
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        Product product = productRepository.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        apply(product, request, product);
        Inventory inventory = lockedInventory(id);
        int change = request.stockQuantity() - inventory.getAvailableQuantity();
        inventory.setAvailableQuantity(request.stockQuantity());
        if (change != 0) {
            ledger.record(inventory, MovementType.ADJUSTMENT, change, 0, "Product edited", null,
                    InventoryLedger.currentActor(), null);
        }
        return ProductResponse.detailed(productRepository.save(product), inventory.getAvailableQuantity());
    }

    /**
     * Soft delete: the row and its inventory stay so open reservations can still be released and order
     * history keeps resolving, but the product disappears from the shop and cannot be ordered again.
     */
    @Transactional
    public void deleteProduct(Long id) {
        Product product = productRepository.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        product.setDeleted(true);
        productRepository.save(product);
    }

    @Transactional(readOnly = true)
    public StockResponse stock(Long productId) {
        if (!productRepository.existsByIdAndDeletedFalse(productId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
        Inventory inventory = inventory(productId);
        return new StockResponse(productId, inventory.getAvailableQuantity(), inventory.getReservedQuantity(),
                inventory.getAvailableQuantity() + inventory.getReservedQuantity());
    }

    @Transactional
    public void reserveAndPublish(String eventId, Long orderId, List<SagaEvents.LineItem> items) {
        if (processedEvents.markIfNew(eventId) == 0) return;

        boolean reserved;
        String reason = "Insufficient stock";
        try {
            reserved = reserve(orderId, items);
        } catch (ResponseStatusException exception) {
            reserved = false;
            reason = exception.getReason() == null ? "Product inventory unavailable" : exception.getReason();
        }
        if (reserved) {
            outboxEvents.publish(EventTopics.INVENTORY_EVENTS, orderId, new SagaEvents.InventoryReserved(orderId));
        } else {
            outboxEvents.publish(EventTopics.INVENTORY_EVENTS, orderId,
                    new SagaEvents.InventoryReservationFailed(orderId, reason));
        }
    }

    @Transactional
    public void releaseReservation(String eventId, Long orderId) {
        if (processedEvents.markIfNew(eventId) == 0) return;

        for (InventoryReservation reservation : reservationRepository
                .findAllByOrderIdOrderByProductId(orderId)) {
            if (reservation.getStatus() == ReservationStatus.RELEASED) continue;

            Inventory inventory = lockedInventory(reservation.getProductId());
            if (reservation.getStatus() == ReservationStatus.COMMITTED) {
                // The order had already been sold: cancelling puts the units back on the shelf.
                inventory.setAvailableQuantity(inventory.getAvailableQuantity() + reservation.getQuantity());
                reservation.setStatus(ReservationStatus.RELEASED);
                ledger.record(inventory, MovementType.RELEASE, reservation.getQuantity(), 0,
                        "Order cancelled after sale", null, InventoryLedger.SYSTEM, orderId);
                continue;
            }
            if (inventory.getReservedQuantity() < reservation.getQuantity()) {
                throw new IllegalStateException("Reserved inventory is lower than the order reservation");
            }
            inventory.setReservedQuantity(inventory.getReservedQuantity() - reservation.getQuantity());
            inventory.setAvailableQuantity(inventory.getAvailableQuantity() + reservation.getQuantity());
            reservation.setStatus(ReservationStatus.RELEASED);
            ledger.record(inventory, MovementType.RELEASE, 0, -reservation.getQuantity(), "Order cancelled", null,
                    InventoryLedger.SYSTEM, orderId);
        }
    }

    /** A confirmed (paid) order turns its reserved units into a sale, which removes them from on-hand. */
    @Transactional
    public void commitReservation(String eventId, Long orderId) {
        if (processedEvents.markIfNew(eventId) == 0) return;

        for (InventoryReservation reservation : reservationRepository
                .findAllByOrderIdOrderByProductId(orderId)) {
            if (reservation.getStatus() != ReservationStatus.RESERVED) continue;

            Inventory inventory = lockedInventory(reservation.getProductId());
            if (inventory.getReservedQuantity() < reservation.getQuantity()) {
                throw new IllegalStateException("Reserved inventory is lower than the order reservation");
            }
            inventory.setReservedQuantity(inventory.getReservedQuantity() - reservation.getQuantity());
            reservation.setStatus(ReservationStatus.COMMITTED);
            ledger.record(inventory, MovementType.SALE, -reservation.getQuantity(), -reservation.getQuantity(),
                    "Order confirmed", null, InventoryLedger.SYSTEM, orderId);
        }
    }

    private boolean reserve(Long orderId, List<SagaEvents.LineItem> items) {
        Map<Long, Integer> requested = new TreeMap<>();
        for (SagaEvents.LineItem item : items) {
            if (item.quantity() < 1) return false;
            requested.merge(item.productId(), item.quantity(), Math::addExact);
        }

        Map<Long, InventoryReservation> reservations = new TreeMap<>();
        reservationRepository.findAllByOrderIdOrderByProductId(orderId)
                .forEach(reservation -> reservations.put(reservation.getProductId(), reservation));

        TreeSet<Long> productIds = new TreeSet<>(requested.keySet());
        productIds.addAll(reservations.keySet());
        Map<Long, Inventory> inventories = new TreeMap<>();
        for (Long productId : productIds) {
            inventories.put(productId, lockedInventory(productId));
        }

        // Re-reserving an order that had been sold (an edited, confirmed order): the earlier sale is undone first.
        for (InventoryReservation reservation : reservations.values()) {
            if (reservation.getStatus() != ReservationStatus.COMMITTED) continue;
            Inventory inventory = inventories.get(reservation.getProductId());
            inventory.setAvailableQuantity(inventory.getAvailableQuantity() + reservation.getQuantity());
            reservation.setStatus(ReservationStatus.RELEASED);
            ledger.record(inventory, MovementType.RELEASE, reservation.getQuantity(), 0, "Order edited after sale",
                    null, InventoryLedger.SYSTEM, orderId);
        }

        Set<Long> deletedProducts = new HashSet<>();
        productRepository.findAllById(productIds).stream().filter(Product::isDeleted)
                .forEach(product -> deletedProducts.add(product.getId()));

        for (Long productId : productIds) {
            Inventory inventory = inventories.get(productId);
            InventoryReservation reservation = reservations.get(productId);
            int current = reservation != null && reservation.getStatus() == ReservationStatus.RESERVED
                    ? reservation.getQuantity() : 0;
            int delta = requested.getOrDefault(productId, 0) - current;
            if (delta > 0 && deletedProducts.contains(productId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Product is no longer available");
            }
            if (delta > inventory.getAvailableQuantity()) return false;
        }

        for (Long productId : productIds) {
            Inventory inventory = inventories.get(productId);
            InventoryReservation reservation = reservations.get(productId);
            int target = requested.getOrDefault(productId, 0);
            int current = reservation != null && reservation.getStatus() == ReservationStatus.RESERVED
                    ? reservation.getQuantity() : 0;
            int delta = target - current;
            inventory.setAvailableQuantity(inventory.getAvailableQuantity() - delta);
            inventory.setReservedQuantity(inventory.getReservedQuantity() + delta);
            if (delta != 0) {
                ledger.record(inventory, delta > 0 ? MovementType.RESERVATION : MovementType.RELEASE, 0, delta,
                        delta > 0 ? "Order placed" : "Order edited", null, InventoryLedger.SYSTEM, orderId);
            }

            if (target > 0) {
                if (reservation == null) {
                    reservation = new InventoryReservation(orderId, productId, target);
                }
                reservation.setQuantity(target);
                reservation.setStatus(ReservationStatus.RESERVED);
                reservationRepository.save(reservation);
            } else if (reservation != null && current > 0) {
                reservation.setStatus(ReservationStatus.RELEASED);
            }
        }
        return true;
    }

    /**
     * Copies the request onto the product, resolving brand/category/subcategory. A reference that is already on
     * the product may stay even if it has since been deactivated; picking a different one requires it to be active.
     */
    private void apply(Product product, ProductRequest request, Product current) {
        Brand brand = brandRepository.findById(request.brandId())
                .orElseThrow(() -> ApiException.invalid("Brand not found", "brandId", "Select an existing brand"));
        if (!brand.isActive() && (current == null || !current.getBrand().getId().equals(brand.getId()))) {
            throw ApiException.invalid("Brand is inactive", "brandId", "This brand is inactive");
        }
        Category category = categoryRepository.findById(request.categoryId()).orElseThrow(
                () -> ApiException.invalid("Category not found", "categoryId", "Select an existing category"));
        if (!category.isActive()
                && (current == null || !current.getCategory().getId().equals(category.getId()))) {
            throw ApiException.invalid("Category is inactive", "categoryId", "This category is inactive");
        }
        Subcategory subcategory = null;
        if (request.subcategoryId() != null) {
            subcategory = subcategoryRepository.findById(request.subcategoryId()).orElseThrow(() ->
                    ApiException.invalid("Subcategory not found", "subcategoryId", "Select an existing subcategory"));
            if (!subcategory.getCategory().getId().equals(category.getId())) {
                throw ApiException.invalid("Subcategory does not belong to the selected category", "subcategoryId",
                        "Subcategory does not belong to the selected category");
            }
            boolean unchanged = current != null && current.getSubcategory() != null
                    && current.getSubcategory().getId().equals(subcategory.getId());
            if (!subcategory.isActive() && !unchanged) {
                throw ApiException.invalid("Subcategory is inactive", "subcategoryId", "This subcategory is inactive");
            }
        }
        product.setName(request.name().trim());
        product.setDescription(request.description());
        product.setPrice(request.price());
        product.setBrand(brand);
        product.setCategory(category);
        product.setSubcategory(subcategory);
        product.setImageUrl(request.imageUrl());
        if (request.images() != null) {
            product.getImages().clear();
            request.images().stream().map(String::trim).forEach(product.getImages()::add);
        }
        if (request.specs() != null) {
            product.getSpecs().clear();
            request.specs().forEach(s -> product.getSpecs().add(new ProductSpec(s.label().trim(), s.value().trim())));
        }
    }

    private Inventory lockedInventory(Long productId) {
        return inventoryRepository.findByProductId(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Product inventory not found"));
    }

    private Inventory inventory(Long productId) {
        return inventoryRepository.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product inventory not found"));
    }
}
