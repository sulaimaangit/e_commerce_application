package com.example.product_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.product_service.dto.ProductRequest;
import com.example.product_service.entity.Category;
import com.example.product_service.entity.Product;
import com.example.product_service.repository.CategoryRepository;
import com.example.product_service.repository.ProductRepository;
import com.example.product_service.service.serviceImpl.ProductServiceImpl;
import com.example.ecommerce.events.EventPublisher;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProductServiceImplTest {
    @Mock ProductRepository productRepository;
    @Mock CategoryRepository categoryRepository;
    @Mock EventPublisher eventPublisher;
    @InjectMocks ProductServiceImpl productService;

    @Test
    void createMapsValidatedProductFieldsAndImageUrl() {
        ProductRequest request = new ProductRequest(" Lamp ", " Desk lamp ", new BigDecimal("24.50"),
                12, " Brand ", " Lighting ", " Desk ", "https://cdn.example.com/lamp.png");
        Category category = new Category();
        category.setName("Lighting");
        when(categoryRepository.findByNameIgnoreCase("Lighting")).thenReturn(Optional.of(category));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
            Product saved = invocation.getArgument(0);
            saved.setId(4L);
            return saved;
        });

        Product saved = productService.create(request);

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("Lamp");
        assertThat(captor.getValue().getCategory()).isEqualTo("Lighting");
        assertThat(captor.getValue().getImageUrl()).isEqualTo("https://cdn.example.com/lamp.png");
        assertThat(saved.getId()).isEqualTo(4L);
        verify(eventPublisher).publish(any(), any(), any());
    }
}
