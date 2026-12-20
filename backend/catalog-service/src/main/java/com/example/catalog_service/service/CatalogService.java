package com.example.catalog_service.service;

import com.example.catalog_service.dto.CategoryRequest;
import com.example.catalog_service.dto.CategoryResponse;
import com.example.catalog_service.dto.ProductRequest;
import com.example.catalog_service.dto.ProductResponse;
import com.example.catalog_service.dto.StockResponse;
import com.example.catalog_service.entity.Category;
import com.example.catalog_service.entity.Inventory;
import com.example.catalog_service.entity.Product;
import com.example.catalog_service.repository.CategoryRepository;
import com.example.catalog_service.repository.InventoryRepository;
import com.example.catalog_service.repository.ProcessedEventRepository;
import com.example.catalog_service.repository.ProductRepository;
import com.example.catalog_service.outbox.OutboxEventWriter;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import java.util.List;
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
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        return ProductResponse.from(product, inventory(id).getAvailableQuantity());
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
        if (!productRepository.existsById(productId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
        Inventory inventory = inventory(productId);
        return new StockResponse(productId, inventory.getAvailableQuantity(), inventory.getReservedQuantity(),
                inventory.getAvailableQuantity() + inventory.getReservedQuantity());
    }

    @Transactional
    public boolean reserve(List<com.example.ecommerce.events.SagaEvents.LineItem> items) {
        var inventories = items.stream().map(item -> inventory(item.productId())).toList();
        for (int i = 0; i < items.size(); i++) {
            if (inventories.get(i).getAvailableQuantity() < items.get(i).quantity()) return false;
        }
        for (int i = 0; i < items.size(); i++) {
            Inventory inventory = inventories.get(i);
            int quantity = items.get(i).quantity();
            inventory.setAvailableQuantity(inventory.getAvailableQuantity() - quantity);
            inventory.setReservedQuantity(inventory.getReservedQuantity() + quantity);
        }
        return true;
    }

    @Transactional
    public void reserveAndPublish(String eventId, Long orderId, List<SagaEvents.LineItem> items) {
        if (processedEvents.markIfNew(eventId) == 0) return;

        boolean reserved;
        String reason = "Insufficient stock";
        try {
            reserved = reserve(items);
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

    private Inventory inventory(Long productId) {
        return inventoryRepository.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product inventory not found"));
    }
}
