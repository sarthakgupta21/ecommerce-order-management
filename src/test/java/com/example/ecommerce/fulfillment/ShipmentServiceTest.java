package com.example.ecommerce.fulfillment;

import com.example.ecommerce.fulfillment.model.Shipment;
import com.example.ecommerce.fulfillment.model.ShipmentStatus;
import com.example.ecommerce.fulfillment.repo.ShipmentRepository;
import com.example.ecommerce.fulfillment.service.ShipmentService;
import com.example.ecommerce.order.model.Order;
import com.example.ecommerce.order.model.OrderItem;
import com.example.ecommerce.order.model.OrderStatus;
import com.example.ecommerce.order.repo.OrderItemRepository;
import com.example.ecommerce.order.repo.OrderRepository;
import com.example.ecommerce.order.repo.OrderStatusHistoryRepository;

import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.common.exception.ForbiddenException;
import com.example.ecommerce.user.model.Role;
import com.example.ecommerce.warehouse.service.InventoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShipmentServiceTest {

    @Mock
    private ShipmentRepository shipmentRepository;
    @Mock
    private OrderItemRepository orderItemRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderStatusHistoryRepository historyRepository;
    @Mock
    private InventoryService inventoryService;

    private ShipmentService shipmentService;

    @BeforeEach
    void setUp() {
        shipmentService = new ShipmentService(shipmentRepository, orderItemRepository, orderRepository, historyRepository, inventoryService);
    }

    private Shipment shipmentWith(Long id, Long orderId, Long warehouseId, ShipmentStatus status) {
        return Shipment.builder().id(id).orderId(orderId).warehouseId(warehouseId).status(status).build();
    }

    @Test
    void advancesFromPendingToPackedAndStampsTimestamp() {
        Shipment shipment = shipmentWith(1L, 100L, 5L, ShipmentStatus.PENDING);
        when(shipmentRepository.findById(1L)).thenReturn(Optional.of(shipment));
        when(orderRepository.findById(100L)).thenReturn(Optional.of(
                Order.builder().id(100L).status(OrderStatus.CONFIRMED).build()));
        when(shipmentRepository.findByOrderId(100L)).thenReturn(List.of(shipment));

        Shipment result = shipmentService.advanceStatus(1L, ShipmentStatus.PACKED, 9L, Role.ADMIN, null);

        assertThat(result.getStatus()).isEqualTo(ShipmentStatus.PACKED);
        assertThat(result.getPackedAt()).isNotNull();
    }

    @Test
    void rejectsSkippingAStage() {
        Shipment shipment = shipmentWith(1L, 100L, 5L, ShipmentStatus.PENDING);
        when(shipmentRepository.findById(1L)).thenReturn(Optional.of(shipment));

        assertThatThrownBy(() -> shipmentService.advanceStatus(1L, ShipmentStatus.SHIPPED, 9L, Role.ADMIN, null))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectsStaffActingOutsideTheirAssignedWarehouse() {
        Shipment shipment = shipmentWith(1L, 100L, 5L, ShipmentStatus.PENDING);
        when(shipmentRepository.findById(1L)).thenReturn(Optional.of(shipment));

        assertThatThrownBy(() -> shipmentService.advanceStatus(1L, ShipmentStatus.PACKED, 9L, Role.WAREHOUSE_STAFF, 999L))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void allowsStaffActingWithinTheirAssignedWarehouse() {
        Shipment shipment = shipmentWith(1L, 100L, 5L, ShipmentStatus.PENDING);
        when(shipmentRepository.findById(1L)).thenReturn(Optional.of(shipment));
        when(orderRepository.findById(100L)).thenReturn(Optional.of(
                Order.builder().id(100L).status(OrderStatus.CONFIRMED).build()));
        when(shipmentRepository.findByOrderId(100L)).thenReturn(List.of(shipment));

        Shipment result = shipmentService.advanceStatus(1L, ShipmentStatus.PACKED, 9L, Role.WAREHOUSE_STAFF, 5L);

        assertThat(result.getStatus()).isEqualTo(ShipmentStatus.PACKED);
    }

    @Test
    void shippingCommitsInventoryForEveryItemInTheShipment() {
        Shipment shipment = shipmentWith(1L, 100L, 5L, ShipmentStatus.PACKED);
        when(shipmentRepository.findById(1L)).thenReturn(Optional.of(shipment));
        when(orderRepository.findById(100L)).thenReturn(Optional.of(
                Order.builder().id(100L).status(OrderStatus.CONFIRMED).build()));
        when(shipmentRepository.findByOrderId(100L)).thenReturn(List.of(shipment));
        OrderItem item1 = OrderItem.builder().id(1L).productId(10L).warehouseId(5L).quantity(2).build();
        OrderItem item2 = OrderItem.builder().id(2L).productId(11L).warehouseId(5L).quantity(1).build();
        when(orderItemRepository.findByShipmentId(1L)).thenReturn(List.of(item1, item2));

        shipmentService.advanceStatus(1L, ShipmentStatus.SHIPPED, 9L, Role.ADMIN, null);

        verify(inventoryService).commitShipment(10L, 5L, 2);
        verify(inventoryService).commitShipment(11L, 5L, 1);
    }

    @Test
    void orderStageOnlyAdvancesOnceEveryShipmentReachesIt() {
        Shipment shipped = shipmentWith(1L, 100L, 5L, ShipmentStatus.PENDING);
        Shipment stillPending = shipmentWith(2L, 100L, 6L, ShipmentStatus.PENDING);
        when(shipmentRepository.findById(1L)).thenReturn(Optional.of(shipped));
        Order order = Order.builder().id(100L).status(OrderStatus.CONFIRMED).build();
        when(orderRepository.findById(100L)).thenReturn(Optional.of(order));
        when(shipmentRepository.findByOrderId(100L)).thenReturn(List.of(shipped, stillPending));

        shipmentService.advanceStatus(1L, ShipmentStatus.PACKED, 9L, Role.ADMIN, null);

        // Both shipments would need to reach PACKED before the order does - it shouldn't have moved.
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(orderRepository, never()).save(any());
    }
}
