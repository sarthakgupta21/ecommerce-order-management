package com.example.ecommerce.order.event;

import com.example.ecommerce.audit.service.AuditService;
import com.example.ecommerce.fulfillment.model.Shipment;
import com.example.ecommerce.fulfillment.repo.ShipmentRepository;
import com.example.ecommerce.notification.service.NotificationService;
import com.example.ecommerce.order.model.Order;
import com.example.ecommerce.order.model.OrderItem;
import com.example.ecommerce.order.repo.OrderItemRepository;
import com.example.ecommerce.order.repo.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Runs the downstream order-placement pipeline after the checkout transaction has committed, so
 * none of it adds latency to the customer's checkout response. Each concern is its own listener
 * method so a failure in one (e.g. notification) can't block or delay the others.
 */
@org.springframework.stereotype.Component
public class OrderEventListener {

    private static final Logger log = LoggerFactory.getLogger(OrderEventListener.class);

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ShipmentRepository shipmentRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public OrderEventListener(OrderRepository orderRepository, OrderItemRepository orderItemRepository,
                               ShipmentRepository shipmentRepository, NotificationService notificationService,
                               AuditService auditService) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.shipmentRepository = shipmentRepository;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    /**
     * Groups the order's items by the warehouse already chosen for each during checkout's
     * synchronous reservation step, and creates one Shipment per group. This is bookkeeping, not
     * a routing decision - which warehouse fulfills which unit was already decided atomically
     * inside the checkout transaction.
     */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void createShipments(OrderPlacedEvent event) {
        List<OrderItem> items = orderItemRepository.findByOrderId(event.orderId());
        Map<Long, List<OrderItem>> byWarehouse = items.stream().collect(Collectors.groupingBy(OrderItem::getWarehouseId));

        for (Map.Entry<Long, List<OrderItem>> entry : byWarehouse.entrySet()) {
            Shipment shipment = shipmentRepository.save(Shipment.builder()
                    .orderId(event.orderId())
                    .warehouseId(entry.getKey())
                    .build());
            for (OrderItem item : entry.getValue()) {
                item.setShipmentId(shipment.getId());
                orderItemRepository.save(item);
            }
        }
        log.info("Created {} shipment(s) for order {}", byWarehouse.size(), event.orderId());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void notifyCustomer(OrderPlacedEvent event) {
        Order order = orderRepository.findById(event.orderId()).orElse(null);
        if (order == null) {
            return;
        }
        notificationService.send(order.getCustomerId(), order.getId(), "ORDER_CONFIRMED",
                "Your order #" + order.getId() + " for " + order.getTotalAmount() + " has been confirmed.");
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void recordAudit(OrderPlacedEvent event) {
        Order order = orderRepository.findById(event.orderId()).orElse(null);
        if (order == null) {
            return;
        }
        auditService.record("ORDER", order.getId(), "ORDER_PLACED", order.getCustomerId(),
                "Order placed with total " + order.getTotalAmount());
    }
}
