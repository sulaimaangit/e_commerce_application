package com.example.inventory_service.service;

import com.example.inventory_service.dto.ReservationItemRequest;
import com.example.inventory_service.dto.ReservationRequest;
import com.example.inventory_service.dto.ReservationResponse;
import com.example.inventory_service.dto.StockResponse;
import com.example.inventory_service.entity.InventoryReservation;
import com.example.inventory_service.entity.InventoryReservationItem;
import com.example.inventory_service.entity.InventoryStock;
import com.example.inventory_service.entity.ReservationStatus;
import com.example.inventory_service.repository.InventoryReservationRepository;
import com.example.inventory_service.repository.InventoryStockRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
@RequiredArgsConstructor
public class InventoryServiceImpl implements InventoryService {
    private final InventoryStockRepository stockRepository;
    private final InventoryReservationRepository reservationRepository;

    @Override
    @Transactional(readOnly = true)
    public StockResponse getStock(Long productId) {
        return stockRepository.findById(productId).map(StockResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventory record not found"));
    }

    @Override
    public StockResponse setStock(Long productId, int onHand) {
        if (onHand < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock cannot be negative");
        }
        InventoryStock stock = stockRepository.findForUpdate(productId).orElseGet(() -> {
            InventoryStock created = new InventoryStock();
            created.setProductId(productId);
            created.setReserved(0);
            return created;
        });
        if (onHand < stock.getReserved()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "On-hand quantity cannot be lower than already reserved stock");
        }
        stock.setOnHand(onHand);
        return StockResponse.from(stockRepository.save(stock));
    }

    @Override
    public StockResponse initializeStock(Long productId, int onHand) {
        if (onHand < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock cannot be negative");
        InventoryStock stock = stockRepository.findForUpdate(productId).orElseGet(() -> {
            InventoryStock created = new InventoryStock();
            created.setProductId(productId);
            created.setOnHand(onHand);
            created.setReserved(0);
            return stockRepository.save(created);
        });
        return StockResponse.from(stock);
    }

    @Override
    public ReservationResponse reserve(ReservationRequest request) {
        Map<Long, Integer> requested = aggregate(request.items());
        InventoryReservation reservation = reservationRepository.findByOrderIdForUpdate(request.orderId()).orElse(null);
        ReservationStatus previousStatus = reservation == null ? null : reservation.getStatus();
        if (previousStatus == ReservationStatus.RELEASED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Released reservation cannot be reused");
        }

        Map<Long, Integer> previousItems = reservation == null ? Map.of() : reservation.getItems().stream()
                .collect(Collectors.toMap(InventoryReservationItem::getProductId, InventoryReservationItem::getQuantity));
        List<Long> allProductIds = new ArrayList<>(requested.keySet());
        previousItems.keySet().stream().filter(id -> !requested.containsKey(id)).forEach(allProductIds::add);
        Map<Long, InventoryStock> stocks = stockRepository.findAllForUpdate(allProductIds).stream()
                .collect(Collectors.toMap(InventoryStock::getProductId, Function.identity()));

        if (previousStatus == ReservationStatus.COMMITTED) {
            previousItems.forEach((productId, quantity) -> {
                InventoryStock stock = requireStock(stocks, productId);
                stock.setOnHand(stock.getOnHand() + quantity);
            });
        }

        for (Long productId : allProductIds) {
            InventoryStock stock = requireStock(stocks, productId);
            int currentlyHeld = previousStatus == ReservationStatus.RESERVED
                    ? previousItems.getOrDefault(productId, 0) : 0;
            int wanted = requested.getOrDefault(productId, 0);
            int availableAfterReplacingOwnReservation = stock.getOnHand() - stock.getReserved() + currentlyHeld;
            if (wanted > availableAfterReplacingOwnReservation) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Insufficient stock for product " + productId);
            }
            stock.setReserved(stock.getReserved() - currentlyHeld + wanted);
        }

        if (reservation == null) {
            reservation = new InventoryReservation();
            reservation.setOrderId(request.orderId());
        } else {
            Map<Long, InventoryReservationItem> existingItems = reservation.getItems().stream()
                    .collect(Collectors.toMap(InventoryReservationItem::getProductId, Function.identity()));
            reservation.getItems().removeIf(item -> !requested.containsKey(item.getProductId()));
            requested.forEach((productId, quantity) -> {
                InventoryReservationItem existing = existingItems.get(productId);
                if (existing != null) {
                    existing.setQuantity(quantity);
                }
            });
        }
        reservation.setStatus(ReservationStatus.RESERVED);
        for (Map.Entry<Long, Integer> entry : requested.entrySet()) {
            boolean alreadyPresent = reservation.getItems().stream()
                    .anyMatch(item -> item.getProductId().equals(entry.getKey()));
            if (alreadyPresent) continue;
            InventoryReservationItem item = new InventoryReservationItem();
            item.setProductId(entry.getKey());
            item.setQuantity(entry.getValue());
            reservation.addItem(item);
        }
        return ReservationResponse.from(reservationRepository.save(reservation));
    }

    @Override
    public ReservationResponse commit(Long orderId) {
        InventoryReservation reservation = getReservationForUpdate(orderId);
        if (reservation.getStatus() == ReservationStatus.COMMITTED) return ReservationResponse.from(reservation);
        if (reservation.getStatus() != ReservationStatus.RESERVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only a reserved order can be committed");
        }
        Map<Long, InventoryStock> stocks = lockStocks(reservation);
        for (InventoryReservationItem item : reservation.getItems()) {
            InventoryStock stock = requireStock(stocks, item.getProductId());
            if (stock.getReserved() < item.getQuantity() || stock.getOnHand() < item.getQuantity()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Reservation stock is inconsistent");
            }
            stock.setOnHand(stock.getOnHand() - item.getQuantity());
            stock.setReserved(stock.getReserved() - item.getQuantity());
        }
        reservation.setStatus(ReservationStatus.COMMITTED);
        return ReservationResponse.from(reservationRepository.save(reservation));
    }

    @Override
    public ReservationResponse release(Long orderId) {
        InventoryReservation reservation = getReservationForUpdate(orderId);
        if (reservation.getStatus() == ReservationStatus.RELEASED) return ReservationResponse.from(reservation);
        Map<Long, InventoryStock> stocks = lockStocks(reservation);
        for (InventoryReservationItem item : reservation.getItems()) {
            InventoryStock stock = requireStock(stocks, item.getProductId());
            if (reservation.getStatus() == ReservationStatus.RESERVED) {
                if (stock.getReserved() < item.getQuantity()) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Reservation stock is inconsistent");
                }
                stock.setReserved(stock.getReserved() - item.getQuantity());
            } else if (reservation.getStatus() == ReservationStatus.COMMITTED) {
                stock.setOnHand(stock.getOnHand() + item.getQuantity());
            }
        }
        reservation.setStatus(ReservationStatus.RELEASED);
        return ReservationResponse.from(reservationRepository.save(reservation));
    }

    @Override
    public ReservationResponse getReservation(Long orderId) {
        InventoryReservation reservation = reservationRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation not found"));
        return ReservationResponse.from(reservation);
    }

    private InventoryReservation getReservationForUpdate(Long orderId) {
        return reservationRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation not found"));
    }

    private Map<Long, InventoryStock> lockStocks(InventoryReservation reservation) {
        List<Long> productIds = reservation.getItems().stream().map(InventoryReservationItem::getProductId).toList();
        return stockRepository.findAllForUpdate(productIds).stream()
                .collect(Collectors.toMap(InventoryStock::getProductId, Function.identity()));
    }

    private Map<Long, Integer> aggregate(List<ReservationItemRequest> items) {
        Map<Long, Integer> quantities = new TreeMap<>();
        for (ReservationItemRequest item : items) {
            try {
                quantities.merge(item.productId(), item.quantity(), Math::addExact);
            } catch (ArithmeticException exception) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Requested quantity is too large");
            }
        }
        return quantities;
    }

    private InventoryStock requireStock(Map<Long, InventoryStock> stocks, Long productId) {
        InventoryStock stock = stocks.get(productId);
        if (stock == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Inventory record not found for product " + productId);
        }
        return stock;
    }
}
