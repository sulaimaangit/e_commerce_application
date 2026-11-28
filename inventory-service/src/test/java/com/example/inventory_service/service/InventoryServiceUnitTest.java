package com.example.inventory_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.inventory_service.entity.InventoryStock;
import com.example.inventory_service.repository.InventoryReservationRepository;
import com.example.inventory_service.repository.InventoryStockRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class InventoryServiceUnitTest {
    @Mock InventoryStockRepository stockRepository;
    @Mock InventoryReservationRepository reservationRepository;
    @InjectMocks InventoryServiceImpl inventoryService;

    @Test
    void setsInitialStockWithNoReservedUnits() {
        when(stockRepository.findForUpdate(55L)).thenReturn(Optional.empty());
        when(stockRepository.save(any(InventoryStock.class))).thenAnswer(call -> call.getArgument(0));

        var result = inventoryService.setStock(55L, 8);

        assertThat(result.productId()).isEqualTo(55L);
        assertThat(result.available()).isEqualTo(8);
        verify(stockRepository).save(any(InventoryStock.class));
    }
}
