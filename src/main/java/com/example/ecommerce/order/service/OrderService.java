package com.example.ecommerce.order.service;

import com.example.ecommerce.order.model.Order;
import com.example.ecommerce.order.model.OrderItem;
import com.example.ecommerce.order.model.OrderStatus;
import com.example.ecommerce.order.model.OrderStatusHistory;
import com.example.ecommerce.order.repo.OrderItemRepository;
import com.example.ecommerce.order.repo.OrderRepository;
import com.example.ecommerce.order.repo.OrderStatusHistoryRepository;

import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.common.exception.ForbiddenException;
import com.example.ecommerce.common.exception.ResourceNotFoundException;
import com.example.ecommerce.payment.service.PaymentGateway;
import com.example.ecommerce.payment.model.PaymentGatewayResult;
import com.example.ecommerce.payment.repo.PaymentRepository;
import com.example.ecommerce.payment.model.PaymentStatus;
import com.example.ecommerce.warehouse.service.InventoryService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
public class OrderService {

    /** Cancellation is only allowed before anything has physically left a warehouse. */
    private static final Set<OrderStatus> CANCELLABLE = EnumSet.of(OrderStatus.PLACED, OrderStatus.CONFIRMED);

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final PaymentRepository paymentRepository;
    private final InventoryService inventoryService;
    private final PaymentGateway paymentGateway;

    public OrderService(OrderRepository orderRepository, OrderItemRepository orderItemRepository,
                         OrderStatusHistoryRepository historyRepository, PaymentRepository paymentRepository,
                         InventoryService inventoryService, PaymentGateway paymentGateway) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.historyRepository = historyRepository;
        this.paymentRepository = paymentRepository;
        this.inventoryService = inventoryService;
        this.paymentGateway = paymentGateway;
    }

    @Transactional(readOnly = true)
    public Page<Order> listForCustomer(Long customerId, Pageable pageable) {
        return orderRepository.findByCustomerId(customerId, pageable);
    }

    @Transactional(readOnly = true)
    public Order getForCustomer(Long customerId, Long orderId) {
        Order order = findById(orderId);
        requireOwner(order, customerId);
        return order;
    }

    @Transactional(readOnly = true)
    public Order findById(Long orderId) {
        return orderRepository.findById(orderId).orElseThrow(() -> ResourceNotFoundException.of("Order", orderId));
    }

    @Transactional(readOnly = true)
    public List<OrderItem> getItems(Long orderId) {
        return orderItemRepository.findByOrderId(orderId);
    }

    @Transactional(readOnly = true)
    public List<OrderStatusHistory> getHistory(Long orderId) {
        return historyRepository.findByOrderIdOrderByChangedAtAsc(orderId);
    }

    @Transactional
    public Order cancel(Long customerId, Long orderId) {
        Order order = findById(orderId);
        requireOwner(order, customerId);
        if (!CANCELLABLE.contains(order.getStatus())) {
            throw new ConflictException("Order can no longer be cancelled once it has entered fulfillment (status: "
                    + order.getStatus() + ")");
        }

        for (OrderItem item : orderItemRepository.findByOrderId(orderId)) {
            inventoryService.release(item.getProductId(), item.getWarehouseId(), item.getQuantity());
        }

        paymentRepository.findByOrderId(orderId).ifPresent(payment -> {
            if (payment.getStatus() == PaymentStatus.CAPTURED) {
                PaymentGatewayResult refund = paymentGateway.refund(payment.getTransactionRef(), payment.getAmount());
                payment.setStatus(PaymentStatus.REFUNDED);
                payment.setTransactionRef(refund.transactionRef());
                paymentRepository.save(payment);
            }
        });

        OrderStatus previous = order.getStatus();
        order.setStatus(OrderStatus.CANCELLED);
        orderRepository.save(order);
        historyRepository.save(OrderStatusHistory.builder()
                .orderId(orderId)
                .fromStatus(previous)
                .toStatus(OrderStatus.CANCELLED)
                .changedBy(customerId)
                .notes("Cancelled by customer")
                .build());
        return order;
    }

    private void requireOwner(Order order, Long customerId) {
        if (!order.getCustomerId().equals(customerId)) {
            throw new ForbiddenException("You do not have access to this order");
        }
    }
}
