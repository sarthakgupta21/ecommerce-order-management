package com.example.ecommerce.warehouse;

import com.example.ecommerce.warehouse.model.InventoryItem;
import com.example.ecommerce.warehouse.model.Warehouse;
import com.example.ecommerce.warehouse.model.WarehouseAllocation;
import com.example.ecommerce.warehouse.repo.InventoryItemRepository;
import com.example.ecommerce.warehouse.service.InventoryService;

import com.example.ecommerce.common.exception.ConflictException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private InventoryItemRepository inventoryItemRepository;

    private InventoryService inventoryService;

    private final Warehouse warehouseA = Warehouse.builder().id(1L).name("A").active(true).build();
    private final Warehouse warehouseB = Warehouse.builder().id(2L).name("B").active(true).build();

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        inventoryService = new InventoryService(inventoryItemRepository);
    }

    private InventoryItem itemAt(Warehouse warehouse, int onHand, int reserved) {
        return InventoryItem.builder().warehouse(warehouse).quantityOnHand(onHand).quantityReserved(reserved).build();
    }

    @Test
    void reservesFullyFromASingleWarehouseWhenSufficient() {
        when(inventoryItemRepository.findAvailableForProductOrderedByAvailability(10L))
                .thenReturn(List.of(itemAt(warehouseA, 20, 0)));
        when(inventoryItemRepository.tryReserve(10L, 1L, 5)).thenReturn(1);

        List<WarehouseAllocation> allocations = inventoryService.reserveAcrossWarehouses(10L, 5);

        assertThat(allocations).containsExactly(new WarehouseAllocation(1L, 5));
        verify(inventoryItemRepository, times(1)).tryReserve(10L, 1L, 5);
    }

    @Test
    void splitsReservationAcrossWarehousesWhenFirstCannotCoverIt() {
        when(inventoryItemRepository.findAvailableForProductOrderedByAvailability(10L))
                .thenReturn(List.of(itemAt(warehouseA, 3, 0), itemAt(warehouseB, 10, 0)));
        when(inventoryItemRepository.tryReserve(10L, 1L, 3)).thenReturn(1);
        when(inventoryItemRepository.tryReserve(10L, 2L, 2)).thenReturn(1);

        List<WarehouseAllocation> allocations = inventoryService.reserveAcrossWarehouses(10L, 5);

        assertThat(allocations).containsExactlyInAnyOrder(
                new WarehouseAllocation(1L, 3), new WarehouseAllocation(2L, 2));
    }

    @Test
    void throwsConflictWhenTotalAvailableAcrossWarehousesIsInsufficient() {
        when(inventoryItemRepository.findAvailableForProductOrderedByAvailability(10L))
                .thenReturn(List.of(itemAt(warehouseA, 2, 0)));
        when(inventoryItemRepository.tryReserve(eq(10L), eq(1L), anyInt())).thenReturn(1);

        assertThatThrownBy(() -> inventoryService.reserveAcrossWarehouses(10L, 5))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Insufficient stock");
    }

    @Test
    void movesOnToNextWarehouseWhenAConcurrentRequestWonTheRace() {
        when(inventoryItemRepository.findAvailableForProductOrderedByAvailability(10L))
                .thenReturn(List.of(itemAt(warehouseA, 5, 0), itemAt(warehouseB, 5, 0)));
        // Warehouse A looked available when read, but a concurrent request reserved it first (0 rows updated).
        when(inventoryItemRepository.tryReserve(10L, 1L, 5)).thenReturn(0);
        when(inventoryItemRepository.tryReserve(10L, 2L, 5)).thenReturn(1);

        List<WarehouseAllocation> allocations = inventoryService.reserveAcrossWarehouses(10L, 5);

        assertThat(allocations).containsExactly(new WarehouseAllocation(2L, 5));
    }

    @Test
    void releaseThrowsIllegalStateWhenRepositoryReportsNoRowsUpdated() {
        when(inventoryItemRepository.release(10L, 1L, 5)).thenReturn(0);

        assertThatThrownBy(() -> inventoryService.release(10L, 1L, 5))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void commitShipmentDelegatesToRepositoryAndSucceeds() {
        when(inventoryItemRepository.commitShipment(10L, 1L, 5)).thenReturn(1);

        inventoryService.commitShipment(10L, 1L, 5);

        verify(inventoryItemRepository).commitShipment(10L, 1L, 5);
    }

    @Test
    void restockThrowsIllegalStateWhenNoMatchingInventoryRow() {
        when(inventoryItemRepository.restock(10L, 1L, 5)).thenReturn(0);

        assertThatThrownBy(() -> inventoryService.restock(10L, 1L, 5))
                .isInstanceOf(IllegalStateException.class);
    }
}
