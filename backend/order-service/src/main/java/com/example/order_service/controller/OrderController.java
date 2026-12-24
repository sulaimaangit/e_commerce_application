package com.example.order_service.controller;

import com.example.order_service.dto.OrderCreateRequest;
import com.example.order_service.dto.OrderPageResponse;
import com.example.order_service.dto.OrderResponse;
import com.example.order_service.service.OrderService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {
    private static final Logger log = LoggerFactory.getLogger(OrderController.class);
    private final OrderService orderService;
    @Value("${app.idempotency.required:false}")
    private boolean idempotencyRequired;

    @PostMapping
    public ResponseEntity<OrderResponse> create(Principal principal,
            @RequestHeader(name = "Idempotency-Key", required = false) UUID key,
            @Valid @RequestBody OrderCreateRequest request) {
        requireVerifiedEmail(principal);
        if (key == null) {
            if (idempotencyRequired) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key header is required");
            }
            log.warn("Order creation request received without an Idempotency-Key");
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(OrderResponse.from(orderService.create(principal.getName(), customerName(principal), request)));
        }
        var result = orderService.createIdempotent(principal.getName(), customerName(principal), request, key);
        return ResponseEntity.status(result.status()).body(result.body());
    }

    @GetMapping
    public OrderPageResponse listMine(Principal principal,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return OrderPageResponse.from(orderService.listMine(principal.getName(), pageRequest(page, size))
                .map(OrderResponse::from));
    }

    @GetMapping("/{id}")
    public OrderResponse getMine(Principal principal, @PathVariable Long id) {
        return OrderResponse.withTimeline(orderService.getMine(principal.getName(), id));
    }

    @PutMapping("/{id}")
    public OrderResponse edit(Principal principal, @PathVariable Long id,
            @Valid @RequestBody OrderCreateRequest request) {
        return OrderResponse.from(orderService.edit(principal.getName(), id, request));
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(Principal principal, @PathVariable Long id) {
        return OrderResponse.from(orderService.cancel(principal.getName(), id));
    }

    /**
     * Orders need a verified email address. The decision comes from the signed {@code emailVerified} claim of the
     * access token, so it holds no matter which client calls the API. A token without the claim was issued before
     * verification existed, when every existing account was marked verified, so it is let through; it expires within
     * minutes and its replacement always carries the claim.
     */
    static void requireVerifiedEmail(Principal principal) {
        if (principal instanceof org.springframework.security.authentication.AbstractAuthenticationToken token
                && token.getPrincipal() instanceof org.springframework.security.oauth2.jwt.Jwt jwt
                && Boolean.FALSE.equals(jwt.getClaim("emailVerified"))) {
            throw new com.example.order_service.exception.EmailNotVerifiedException();
        }
    }

    /** The display name from the access token, kept on the order so admins see who bought without another call. */
    private static String customerName(Principal principal) {
        if (principal instanceof org.springframework.security.authentication.AbstractAuthenticationToken token
                && token.getPrincipal() instanceof org.springframework.security.oauth2.jwt.Jwt jwt) {
            return jwt.getClaimAsString("name");
        }
        return null;
    }

    private PageRequest pageRequest(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Page must be non-negative and size must be between 1 and 100");
        }
        return PageRequest.of(page, size);
    }
}
