package com.example.order_service.cart.service;

import com.example.order_service.cart.dto.CartItemResponse;
import com.example.order_service.cart.dto.CartResponse;
import com.example.order_service.cart.entity.CartItem;
import com.example.order_service.cart.repository.CartItemRepository;
import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.ProductDetails;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional
public class CartService {
    static final int MAX_QUANTITY = 100;
    /** As many as one order may have. Showing a cart costs a catalog lookup per line. */
    static final int MAX_LINES = 50;
    private final CartItemRepository cartItemRepository;
    private final ProductCatalogClient productCatalogClient;

    public CartResponse add(String ownerEmail, Long productId, int quantity) {
        if (quantity < 1 || quantity > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity must be between 1 and 100");
        }
        ProductDetails product = product(productId);
        List<CartItem> cart = cartItemRepository.findAllByOwnerEmailOrderByIdAsc(ownerEmail);
        CartItem item = cart.stream()
                .filter(existing -> existing.getProductId().equals(productId)).findFirst().orElseGet(() -> {
                    if (cart.size() >= MAX_LINES) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                "Your cart can hold at most " + MAX_LINES + " different products");
                    }
                    CartItem created = new CartItem();
                    created.setOwnerEmail(ownerEmail);
                    created.setProductId(productId);
                    return created;
                });
        if (item.getQuantity() + quantity > MAX_QUANTITY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "You can have at most " + MAX_QUANTITY + " of one product in your cart");
        }
        item.setQuantity(item.getQuantity() + quantity);
        cartItemRepository.save(item);
        return get(ownerEmail);
    }

    @Transactional(readOnly = true)
    public CartResponse get(String ownerEmail) {
        List<CartItemResponse> responses = new ArrayList<>();
        int totalQuantity = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (CartItem item : cartItemRepository.findAllByOwnerEmailOrderByIdAsc(ownerEmail)) {
            ProductDetails product;
            try {
                product = product(item.getProductId());
            } catch (ResponseStatusException exception) {
                // The product was deleted from the catalog; hide it instead of failing the whole cart.
                if (exception.getStatusCode() == HttpStatus.NOT_FOUND) continue;
                throw exception;
            }
            CartItemResponse response = CartItemResponse.from(item.getProductId(), item.getQuantity(), product);
            responses.add(response);
            totalQuantity = Math.addExact(totalQuantity, item.getQuantity());
            totalAmount = totalAmount.add(response.lineTotal());
        }
        return new CartResponse(List.copyOf(responses), totalQuantity, totalAmount);
    }

    /** Sets one line's quantity (1-100). 404 if the product is not in this cart. */
    public CartResponse setQuantity(String ownerEmail, Long productId, int quantity) {
        if (quantity < 1 || quantity > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity must be between 1 and 100");
        }
        CartItem item = cartItemRepository.findByOwnerEmailAndProductId(ownerEmail, productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "That product is not in your cart"));
        item.setQuantity(quantity);
        cartItemRepository.save(item);
        return get(ownerEmail);
    }

    /** Removes one line; removing a product that is not in the cart is a no-op, so retries are safe. */
    public CartResponse remove(String ownerEmail, Long productId) {
        cartItemRepository.findByOwnerEmailAndProductId(ownerEmail, productId).ifPresent(cartItemRepository::delete);
        return get(ownerEmail);
    }

    public void clear(String ownerEmail) {
        cartItemRepository.deleteAllByOwnerEmail(ownerEmail);
    }

    private ProductDetails product(Long productId) {
        try {
            ProductDetails product = productCatalogClient.findById(productId);
            if (product == null || product.name() == null || product.price() == null || product.price().signum() <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Product service returned invalid data");
            }
            return product;
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Product lookup failed");
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Product lookup failed");
        }
    }
}
