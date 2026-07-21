package com.example.ecommerce.order.service;

import com.example.ecommerce.order.model.Order;
import com.example.ecommerce.order.model.OrderItem;
import com.example.ecommerce.order.model.OrderStatus;
import com.example.ecommerce.order.model.OrderStatusHistory;
import com.example.ecommerce.order.repo.OrderItemRepository;
import com.example.ecommerce.order.repo.OrderRepository;
import com.example.ecommerce.order.repo.OrderStatusHistoryRepository;

import com.example.ecommerce.cart.model.Cart;
import com.example.ecommerce.cart.model.CartItem;
import com.example.ecommerce.cart.repo.CartItemRepository;
import com.example.ecommerce.cart.repo.CartRepository;
import com.example.ecommerce.cart.service.CartService;
import com.example.ecommerce.cart.model.CartStatus;
import com.example.ecommerce.catalog.model.Product;
import com.example.ecommerce.common.exception.BadRequestException;
import com.example.ecommerce.order.dto.CheckoutRequest;
import com.example.ecommerce.order.event.OrderPlacedEvent;
import com.example.ecommerce.payment.model.Payment;
import com.example.ecommerce.payment.PaymentFailedException;
import com.example.ecommerce.payment.service.PaymentGateway;
import com.example.ecommerce.payment.model.PaymentGatewayResult;
import com.example.ecommerce.payment.repo.PaymentRepository;
import com.example.ecommerce.payment.model.PaymentStatus;
import com.example.ecommerce.pricing.model.DiscountApplication;
import com.example.ecommerce.pricing.model.PricingLine;
import com.example.ecommerce.pricing.service.PricingService;
import com.example.ecommerce.warehouse.service.InventoryService;
import com.example.ecommerce.warehouse.model.WarehouseAllocation;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Ties cart, inventory, pricing and payment into one atomic checkout. On success the order is
 * CONFIRMED; on a declined payment, everything reserved is released and the order is persisted
 * as CANCELLED rather than vanishing, so the customer has a record of what happened. Either way,
 * the downstream pipeline (shipment routing, notification, audit log) is deferred to an
 * after-commit async event so it never adds latency to this response.
 */
@Service
public class CheckoutService {

    private final CartService cartService;
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final InventoryService inventoryService;
    private final PricingService pricingService;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentGateway paymentGateway;
    private final ApplicationEventPublisher eventPublisher;

    public CheckoutService(CartService cartService, CartRepository cartRepository, CartItemRepository cartItemRepository,
                            InventoryService inventoryService, PricingService pricingService, OrderRepository orderRepository,
                            OrderItemRepository orderItemRepository, OrderStatusHistoryRepository historyRepository,
                            PaymentRepository paymentRepository, PaymentGateway paymentGateway,
                            ApplicationEventPublisher eventPublisher) {
        this.cartService = cartService;
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.inventoryService = inventoryService;
        this.pricingService = pricingService;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.historyRepository = historyRepository;
        this.paymentRepository = paymentRepository;
        this.paymentGateway = paymentGateway;
        this.eventPublisher = eventPublisher;
    }

    private record AllocatedLine(Product product, long warehouseId, int quantity) {
    }

    @Transactional(noRollbackFor = PaymentFailedException.class)
    public Order checkout(Long customerId, CheckoutRequest request) {
        Cart cart = cartService.getOrCreateActiveCart(customerId);
        List<CartItem> cartItems = cartItemRepository.findByCartId(cart.getId());
        if (cartItems.isEmpty()) {
            throw new BadRequestException("Cannot checkout an empty cart");
        }

        List<AllocatedLine> allocatedLines = new ArrayList<>();
        List<PricingLine> pricingLines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;

        for (CartItem cartItem : cartItems) {
            Product product = cartItem.getProduct();
            BigDecimal lineSubtotal = product.getPrice().multiply(BigDecimal.valueOf(cartItem.getQuantity()));
            subtotal = subtotal.add(lineSubtotal);
            pricingLines.add(new PricingLine(product.getCategory().getId(), lineSubtotal));

            List<WarehouseAllocation> allocations = inventoryService.reserveAcrossWarehouses(product.getId(), cartItem.getQuantity());
            for (WarehouseAllocation allocation : allocations) {
                allocatedLines.add(new AllocatedLine(product, allocation.warehouseId(), allocation.quantity()));
            }
        }

        DiscountApplication discountApplication = null;
        BigDecimal discountAmount = BigDecimal.ZERO;
        if (request.discountCode() != null && !request.discountCode().isBlank()) {
            discountApplication = pricingService.validateDiscount(request.discountCode(), customerId, subtotal);
            discountAmount = discountApplication.amount();
        }

        BigDecimal taxAmount = pricingService.computeTax(pricingLines, subtotal, discountAmount);
        BigDecimal total = subtotal.subtract(discountAmount).add(taxAmount);

        Order order = orderRepository.save(Order.builder()
                .customerId(customerId)
                .status(OrderStatus.PLACED)
                .subtotal(subtotal)
                .discountId(discountApplication != null ? discountApplication.discount().getId() : null)
                .discountAmount(discountAmount)
                .taxAmount(taxAmount)
                .totalAmount(total)
                .shippingAddress(request.shippingAddress())
                .build());

        for (AllocatedLine line : allocatedLines) {
            orderItemRepository.save(OrderItem.builder()
                    .order(order)
                    .productId(line.product().getId())
                    .warehouseId(line.warehouseId())
                    .productNameSnapshot(line.product().getName())
                    .productSkuSnapshot(line.product().getSku())
                    .unitPriceSnapshot(line.product().getPrice())
                    .quantity(line.quantity())
                    .lineTotal(line.product().getPrice().multiply(BigDecimal.valueOf(line.quantity())))
                    .build());
        }

        recordHistory(order.getId(), null, OrderStatus.PLACED, customerId, null);

        if (discountApplication != null) {
            pricingService.recordRedemption(discountApplication.discount().getId(), customerId, order.getId());
        }

        String paymentMethod = request.paymentMethod() != null ? request.paymentMethod() : "CARD";
        Payment payment = paymentRepository.save(Payment.builder()
                .orderId(order.getId())
                .amount(total)
                .status(PaymentStatus.PENDING)
                .method(paymentMethod)
                .build());

        PaymentGatewayResult result = paymentGateway.charge(total, paymentMethod);

        cart.setStatus(CartStatus.CHECKED_OUT);
        cartRepository.save(cart);

        if (result.success()) {
            payment.setStatus(PaymentStatus.CAPTURED);
            payment.setTransactionRef(result.transactionRef());
            paymentRepository.save(payment);

            order.setStatus(OrderStatus.CONFIRMED);
            orderRepository.save(order);
            recordHistory(order.getId(), OrderStatus.PLACED, OrderStatus.CONFIRMED, customerId, null);

            eventPublisher.publishEvent(new OrderPlacedEvent(order.getId()));
            return order;
        }

        payment.setStatus(PaymentStatus.FAILED);
        paymentRepository.save(payment);

        for (AllocatedLine line : allocatedLines) {
            inventoryService.release(line.product().getId(), line.warehouseId(), line.quantity());
        }

        order.setStatus(OrderStatus.CANCELLED);
        orderRepository.save(order);
        recordHistory(order.getId(), OrderStatus.PLACED, OrderStatus.CANCELLED, customerId, "Payment failed: " + result.failureReason());

        throw new PaymentFailedException(result.failureReason());
    }

    private void recordHistory(Long orderId, OrderStatus from, OrderStatus to, Long changedBy, String notes) {
        historyRepository.save(OrderStatusHistory.builder()
                .orderId(orderId)
                .fromStatus(from)
                .toStatus(to)
                .changedBy(changedBy)
                .notes(notes)
                .build());
    }
}
