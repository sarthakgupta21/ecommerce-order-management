package com.example.ecommerce.returns.service;

import com.example.ecommerce.order.model.Order;
import com.example.ecommerce.order.model.OrderItem;
import com.example.ecommerce.order.model.OrderItemStatus;
import com.example.ecommerce.order.model.OrderStatus;
import com.example.ecommerce.order.model.OrderStatusHistory;
import com.example.ecommerce.order.repo.OrderItemRepository;
import com.example.ecommerce.order.repo.OrderRepository;
import com.example.ecommerce.order.repo.OrderStatusHistoryRepository;
import com.example.ecommerce.returns.model.Refund;
import com.example.ecommerce.returns.model.RefundStatus;
import com.example.ecommerce.returns.model.ReturnRequest;
import com.example.ecommerce.returns.model.ReturnStatus;
import com.example.ecommerce.returns.repo.RefundRepository;
import com.example.ecommerce.returns.repo.ReturnRequestRepository;

import com.example.ecommerce.catalog.model.Product;
import com.example.ecommerce.catalog.repo.ProductRepository;
import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.common.exception.ForbiddenException;
import com.example.ecommerce.common.exception.ResourceNotFoundException;
import com.example.ecommerce.payment.model.Payment;
import com.example.ecommerce.payment.service.PaymentGateway;
import com.example.ecommerce.payment.model.PaymentGatewayResult;
import com.example.ecommerce.payment.repo.PaymentRepository;
import com.example.ecommerce.payment.model.PaymentStatus;
import com.example.ecommerce.pricing.model.PricingLine;
import com.example.ecommerce.pricing.service.PricingService;
import com.example.ecommerce.user.model.Role;
import com.example.ecommerce.warehouse.service.InventoryService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class ReturnService {

    private final ReturnRequestRepository returnRequestRepository;
    private final RefundRepository refundRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentGateway paymentGateway;
    private final InventoryService inventoryService;
    private final PricingService pricingService;
    private final ProductRepository productRepository;

    @Value("${app.order.return-window-days}")
    private long returnWindowDays;

    public ReturnService(ReturnRequestRepository returnRequestRepository, RefundRepository refundRepository,
                          OrderRepository orderRepository, OrderItemRepository orderItemRepository,
                          OrderStatusHistoryRepository historyRepository, PaymentRepository paymentRepository,
                          PaymentGateway paymentGateway, InventoryService inventoryService,
                          PricingService pricingService, ProductRepository productRepository) {
        this.returnRequestRepository = returnRequestRepository;
        this.refundRepository = refundRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.historyRepository = historyRepository;
        this.paymentRepository = paymentRepository;
        this.paymentGateway = paymentGateway;
        this.inventoryService = inventoryService;
        this.pricingService = pricingService;
        this.productRepository = productRepository;
    }

    /** Only whole-line returns are supported (no partial-quantity returns) - see README assumptions. */
    @Transactional
    public ReturnRequest request(Long customerId, Long orderItemId, String reason) {
        OrderItem item = orderItemRepository.findById(orderItemId)
                .orElseThrow(() -> ResourceNotFoundException.of("OrderItem", orderItemId));
        Order order = item.getOrder();

        if (!order.getCustomerId().equals(customerId)) {
            throw new ForbiddenException("You do not have access to this order item");
        }
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new ConflictException("Only delivered orders are eligible for return (current status: " + order.getStatus() + ")");
        }
        Instant returnDeadline = order.getUpdatedAt().plus(Duration.ofDays(returnWindowDays));
        if (Instant.now().isAfter(returnDeadline)) {
            throw new ConflictException("The " + returnWindowDays + "-day return window for this order has passed");
        }
        if (item.getStatus() != OrderItemStatus.ACTIVE) {
            throw new ConflictException("A return has already been requested or completed for this item");
        }

        item.setStatus(OrderItemStatus.RETURN_REQUESTED);
        orderItemRepository.save(item);

        return returnRequestRepository.save(ReturnRequest.builder()
                .orderItemId(item.getId())
                .customerId(customerId)
                .quantity(item.getQuantity())
                .reason(reason)
                .build());
    }

    @Transactional(readOnly = true)
    public List<ReturnRequest> findPending() {
        return returnRequestRepository.findByStatus(ReturnStatus.REQUESTED);
    }

    @Transactional
    public ReturnRequest reject(Long returnRequestId, Long actingUserId, Role actingRole, Long staffWarehouseId) {
        ReturnRequest returnRequest = findRequested(returnRequestId);
        OrderItem item = orderItemRepository.findById(returnRequest.getOrderItemId())
                .orElseThrow(() -> ResourceNotFoundException.of("OrderItem", returnRequest.getOrderItemId()));
        authorizeStaff(actingRole, staffWarehouseId, item.getWarehouseId());

        item.setStatus(OrderItemStatus.ACTIVE);
        orderItemRepository.save(item);

        returnRequest.setStatus(ReturnStatus.REJECTED);
        returnRequest.setDecidedAt(Instant.now());
        returnRequest.setDecidedBy(actingUserId);
        return returnRequestRepository.save(returnRequest);
    }

    @Transactional
    public ReturnRequest approve(Long returnRequestId, Long actingUserId, Role actingRole, Long staffWarehouseId) {
        ReturnRequest returnRequest = findRequested(returnRequestId);
        OrderItem item = orderItemRepository.findById(returnRequest.getOrderItemId())
                .orElseThrow(() -> ResourceNotFoundException.of("OrderItem", returnRequest.getOrderItemId()));
        authorizeStaff(actingRole, staffWarehouseId, item.getWarehouseId());

        Order order = item.getOrder();
        Product product = productRepository.findById(item.getProductId())
                .orElseThrow(() -> ResourceNotFoundException.of("Product", item.getProductId()));

        inventoryService.restock(item.getProductId(), item.getWarehouseId(), item.getQuantity());

        BigDecimal refundAmount = computeRefundAmount(order, item, product.getCategory().getId());

        Refund refund = refundRepository.save(Refund.builder()
                .returnRequestId(returnRequest.getId())
                .amount(refundAmount)
                .status(RefundStatus.PENDING)
                .build());

        Payment payment = paymentRepository.findByOrderId(order.getId())
                .orElseThrow(() -> ResourceNotFoundException.of("Payment for order", order.getId()));
        PaymentGatewayResult result = paymentGateway.refund(payment.getTransactionRef(), refundAmount);

        refund.setStatus(result.success() ? RefundStatus.PROCESSED : RefundStatus.FAILED);
        refund.setProcessedAt(Instant.now());
        refundRepository.save(refund);

        if (result.success()) {
            payment.setAmountRefunded(payment.getAmountRefunded().add(refundAmount));
            payment.setStatus(payment.getAmountRefunded().compareTo(payment.getAmount()) >= 0
                    ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED);
            paymentRepository.save(payment);
        }

        item.setStatus(OrderItemStatus.RETURNED);
        orderItemRepository.save(item);

        returnRequest.setStatus(ReturnStatus.REFUNDED);
        returnRequest.setDecidedAt(Instant.now());
        returnRequest.setDecidedBy(actingUserId);
        returnRequestRepository.save(returnRequest);

        recomputeOrderStatusIfFullyReturned(order, actingUserId);
        return returnRequest;
    }

    private BigDecimal computeRefundAmount(Order order, OrderItem item, Long categoryId) {
        if (order.getSubtotal().compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal discountShare = order.getDiscountAmount()
                .multiply(item.getLineTotal())
                .divide(order.getSubtotal(), 10, RoundingMode.HALF_UP);
        BigDecimal itemTax = pricingService.computeTax(
                List.of(new PricingLine(categoryId, item.getLineTotal())), order.getSubtotal(), order.getDiscountAmount());
        return item.getLineTotal().subtract(discountShare).add(itemTax).setScale(2, RoundingMode.HALF_UP);
    }

    private void recomputeOrderStatusIfFullyReturned(Order order, Long actingUserId) {
        List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());
        boolean allReturned = items.stream().allMatch(i -> i.getStatus() == OrderItemStatus.RETURNED);
        if (allReturned && order.getStatus() != OrderStatus.RETURNED) {
            OrderStatus previous = order.getStatus();
            order.setStatus(OrderStatus.RETURNED);
            orderRepository.save(order);
            historyRepository.save(OrderStatusHistory.builder()
                    .orderId(order.getId())
                    .fromStatus(previous)
                    .toStatus(OrderStatus.RETURNED)
                    .changedBy(actingUserId)
                    .notes("All items returned and refunded")
                    .build());
        }
    }

    private ReturnRequest findRequested(Long returnRequestId) {
        ReturnRequest returnRequest = returnRequestRepository.findById(returnRequestId)
                .orElseThrow(() -> ResourceNotFoundException.of("ReturnRequest", returnRequestId));
        if (returnRequest.getStatus() != ReturnStatus.REQUESTED) {
            throw new ConflictException("Return request has already been decided (status: " + returnRequest.getStatus() + ")");
        }
        return returnRequest;
    }

    private void authorizeStaff(Role actingRole, Long staffWarehouseId, Long itemWarehouseId) {
        if (actingRole == Role.WAREHOUSE_STAFF && (staffWarehouseId == null || !staffWarehouseId.equals(itemWarehouseId))) {
            throw new ForbiddenException("You are not assigned to the warehouse handling this return");
        }
    }
}
