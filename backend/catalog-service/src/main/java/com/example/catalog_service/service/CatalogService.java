package com.example.catalog_service.service;

import com.example.catalog_service.dto.CategoryRequest;
import com.example.catalog_service.dto.CategoryResponse;
import com.example.catalog_service.dto.ProductRequest;
import com.example.catalog_service.dto.ProductResponse;
import com.example.catalog_service.dto.StockResponse;
import com.example.catalog_service.entity.Category;
import com.example.catalog_service.entity.Inventory;
import com.example.catalog_service.entity.InventoryReservation;
import com.example.catalog_service.entity.Product;
import com.example.catalog_service.entity.ReservationStatus;
import com.example.catalog_service.repository.CategoryRepository;
import com.example.catalog_service.repository.InventoryRepository;
import com.example.catalog_service.repository.InventoryReservationRepository;
import com.example.catalog_service.repository.ProcessedEventRepository;
import com.example.catalog_service.repository.ProductRepository;
import com.example.catalog_service.outbox.OutboxEventWriter;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class CatalogService {
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryReservationRepository reservationRepository;
    private final ProcessedEventRepository processedEvents;
    private final OutboxEventWriter outboxEvents;

    @Transactional
    public CategoryResponse createCategory(CategoryRequest request) {
        categoryRepository.findByNameIgnoreCase(request.name()).ifPresent(existing -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Category already exists");
        });
        Category category = new Category();
        category.setName(request.name().trim());
        category.setDescription(request.description());
        return CategoryResponse.from(categoryRepository.save(category));
    }

    @Transactional
    public ProductResponse createProduct(ProductRequest request) {
        Product product = new Product();
        product.setName(request.name().trim());
        product.setDescription(request.description());
        product.setPrice(request.price());
        product.setBrand(request.brand().trim());
        product.setCategory(request.category().trim());
        product.setSubCategory(request.subCategory());
        product.setImageUrl(request.imageUrl());
        Product saved = productRepository.saveAndFlush(product);
        inventoryRepository.save(new Inventory(saved.getId(), request.stockQuantity()));
        return ProductResponse.from(saved, request.stockQuantity());
    }

    @Transactional(readOnly = true)
    public ProductResponse findProduct(Long id) {
        Product product = productRepository.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        return ProductResponse.from(product, inventory(id).getAvailableQuantity());
    }

    /** Updates the product details and sets the sellable stock; units reserved by open orders are untouched. */
    @Transactional
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        Product product = productRepository.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        product.setName(request.name().trim());
        product.setDescription(request.description());
        product.setPrice(request.price());
        product.setBrand(request.brand().trim());
        product.setCategory(request.category().trim());
        product.setSubCategory(request.subCategory());
        product.setImageUrl(request.imageUrl());
        Inventory inventory = lockedInventory(id);
        inventory.setAvailableQuantity(request.stockQuantity());
        return ProductResponse.from(productRepository.save(product), inventory.getAvailableQuantity());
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
    public Page<ProductResponse> search(String search, int page, int size, String sortBy, String direction) {
        if (size < 1 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "size must be between 1 and 100");
        List<String> allowedSorts = List.of("id", "name", "price", "brand", "category");
        String safeSort = allowedSorts.contains(sortBy) ? sortBy : "id";
        Sort.Direction safeDirection = "desc".equalsIgnoreCase(direction) ? Sort.Direction.DESC : Sort.Direction.ASC;
        Pageable pageable = PageRequest.of(Math.max(page, 0), size, Sort.by(safeDirection, safeSort));
        return productRepository.search(search, pageable)
                .map(product -> ProductResponse.from(product, inventory(product.getId()).getAvailableQuantity()));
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
            if (reservation.getStatus() != ReservationStatus.RESERVED) continue;

            Inventory inventory = lockedInventory(reservation.getProductId());
            if (inventory.getReservedQuantity() < reservation.getQuantity()) {
                throw new IllegalStateException("Reserved inventory is lower than the order reservation");
            }
            inventory.setReservedQuantity(inventory.getReservedQuantity() - reservation.getQuantity());
            inventory.setAvailableQuantity(inventory.getAvailableQuantity() + reservation.getQuantity());
            reservation.setStatus(ReservationStatus.RELEASED);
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
