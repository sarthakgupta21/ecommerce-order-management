package com.example.ecommerce.fulfillment.service;

import com.example.ecommerce.fulfillment.model.Shipment;
import com.example.ecommerce.fulfillment.model.ShipmentStatus;
import com.example.ecommerce.fulfillment.repo.ShipmentRepository;

import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.common.exception.ForbiddenException;
import com.example.ecommerce.common.exception.ResourceNotFoundException;
import com.example.ecommerce.order.model.Order;
import com.example.ecommerce.order.model.OrderItem;
import com.example.ecommerce.order.repo.OrderItemRepository;
import com.example.ecommerce.order.repo.OrderRepository;
import com.example.ecommerce.order.model.OrderStatus;
import com.example.ecommerce.order.model.OrderStatusHistory;
import com.example.ecommerce.order.repo.OrderStatusHistoryRepository;
import com.example.ecommerce.user.model.Role;
import com.example.ecommerce.warehouse.service.InventoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

@Service
public class ShipmentService {

    private static final Map<ShipmentStatus, ShipmentStatus> NEXT_STATUS = new EnumMap<>(ShipmentStatus.class);
    static {
        NEXT_STATUS.put(ShipmentStatus.PENDING, ShipmentStatus.PACKED);
        NEXT_STATUS.put(ShipmentStatus.PACKED, ShipmentStatus.SHIPPED);
        NEXT_STATUS.put(ShipmentStatus.SHIPPED, ShipmentStatus.DELIVERED);
    }

    private static final Map<ShipmentStatus, OrderStatus> SHIPMENT_TO_ORDER_STAGE = new EnumMap<>(ShipmentStatus.class);
    static {
        SHIPMENT_TO_ORDER_STAGE.put(ShipmentStatus.PENDING, OrderStatus.CONFIRMED);
        SHIPMENT_TO_ORDER_STAGE.put(ShipmentStatus.PACKED, OrderStatus.PACKED);
        SHIPMENT_TO_ORDER_STAGE.put(ShipmentStatus.SHIPPED, OrderStatus.SHIPPED);
        SHIPMENT_TO_ORDER_STAGE.put(ShipmentStatus.DELIVERED, OrderStatus.DELIVERED);
    }

    private static final EnumSet<OrderStatus> ADVANCEABLE = EnumSet.of(
            OrderStatus.CONFIRMED, OrderStatus.PACKED, OrderStatus.SHIPPED, OrderStatus.DELIVERED);

    private final ShipmentRepository shipmentRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final InventoryService inventoryService;

    public ShipmentService(ShipmentRepository shipmentRepository, OrderItemRepository orderItemRepository,
                            OrderRepository orderRepository, OrderStatusHistoryRepository historyRepository,
                            InventoryService inventoryService) {
        this.shipmentRepository = shipmentRepository;
        this.orderItemRepository = orderItemRepository;
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
        this.inventoryService = inventoryService;
    }

    @Transactional(readOnly = true)
    public List<Shipment> queueForWarehouse(Long warehouseId) {
        return shipmentRepository.findByWarehouseIdAndStatusNot(warehouseId, ShipmentStatus.DELIVERED);
    }

    @Transactional
    public Shipment advanceStatus(Long shipmentId, ShipmentStatus requestedStatus, Long actingUserId, Role actingRole, Long staffWarehouseId) {
        Shipment shipment = shipmentRepository.findById(shipmentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Shipment", shipmentId));

        if (actingRole == Role.WAREHOUSE_STAFF
                && (staffWarehouseId == null || !staffWarehouseId.equals(shipment.getWarehouseId()))) {
            throw new ForbiddenException("You are not assigned to the warehouse handling this shipment");
        }

        ShipmentStatus expectedNext = NEXT_STATUS.get(shipment.getStatus());
        if (expectedNext == null || expectedNext != requestedStatus) {
            throw new ConflictException("Cannot transition shipment from " + shipment.getStatus()
                    + " to " + requestedStatus + " (expected next status: " + expectedNext + ")");
        }

        Instant now = Instant.now();
        shipment.setStatus(requestedStatus);
        switch (requestedStatus) {
            case PACKED -> shipment.setPackedAt(now);
            case SHIPPED -> shipment.setShippedAt(now);
            case DELIVERED -> shipment.setDeliveredAt(now);
            default -> { }
        }
        shipmentRepository.save(shipment);

        if (requestedStatus == ShipmentStatus.SHIPPED) {
            for (OrderItem item : orderItemRepository.findByShipmentId(shipment.getId())) {
                inventoryService.commitShipment(item.getProductId(), item.getWarehouseId(), item.getQuantity());
            }
        }

        recomputeOrderStatus(shipment.getOrderId(), actingUserId);
        return shipment;
    }

    private void recomputeOrderStatus(Long orderId, Long actingUserId) {
        Order order = orderRepository.findById(orderId).orElseThrow(() -> ResourceNotFoundException.of("Order", orderId));
        if (!ADVANCEABLE.contains(order.getStatus())) {
            return;
        }

        List<Shipment> shipments = shipmentRepository.findByOrderId(orderId);
        if (shipments.isEmpty()) {
            return;
        }

        OrderStatus aggregate = shipments.stream()
                .map(s -> SHIPMENT_TO_ORDER_STAGE.get(s.getStatus()))
                .min((a, b) -> Integer.compare(ADVANCEABLE_ORDER.indexOf(a), ADVANCEABLE_ORDER.indexOf(b)))
                .orElse(order.getStatus());

        if (aggregate != order.getStatus() && ADVANCEABLE_ORDER.indexOf(aggregate) > ADVANCEABLE_ORDER.indexOf(order.getStatus())) {
            OrderStatus previous = order.getStatus();
            order.setStatus(aggregate);
            orderRepository.save(order);
            historyRepository.save(OrderStatusHistory.builder()
                    .orderId(orderId)
                    .fromStatus(previous)
                    .toStatus(aggregate)
                    .changedBy(actingUserId)
                    .notes("Derived from shipment status across " + shipments.size() + " warehouse(s)")
                    .build());
        }
    }

    private static final List<OrderStatus> ADVANCEABLE_ORDER =
            List.of(OrderStatus.CONFIRMED, OrderStatus.PACKED, OrderStatus.SHIPPED, OrderStatus.DELIVERED);
}
