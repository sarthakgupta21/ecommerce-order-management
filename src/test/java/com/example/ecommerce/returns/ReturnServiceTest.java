package com.example.ecommerce.returns;

import com.example.ecommerce.order.model.Order;
import com.example.ecommerce.order.model.OrderItem;
import com.example.ecommerce.order.model.OrderItemStatus;
import com.example.ecommerce.order.model.OrderStatus;
import com.example.ecommerce.order.repo.OrderItemRepository;
import com.example.ecommerce.order.repo.OrderRepository;
import com.example.ecommerce.order.repo.OrderStatusHistoryRepository;
import com.example.ecommerce.returns.model.ReturnRequest;
import com.example.ecommerce.returns.model.ReturnStatus;
import com.example.ecommerce.returns.repo.RefundRepository;
import com.example.ecommerce.returns.repo.ReturnRequestRepository;
import com.example.ecommerce.returns.service.ReturnService;

import com.example.ecommerce.catalog.model.Category;
import com.example.ecommerce.catalog.model.Product;
import com.example.ecommerce.catalog.repo.ProductRepository;
import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.common.exception.ForbiddenException;
import com.example.ecommerce.payment.model.Payment;
import com.example.ecommerce.payment.service.PaymentGateway;
import com.example.ecommerce.payment.model.PaymentGatewayResult;
import com.example.ecommerce.payment.repo.PaymentRepository;
import com.example.ecommerce.payment.model.PaymentStatus;
import com.example.ecommerce.pricing.service.PricingService;
import com.example.ecommerce.user.model.Role;
import com.example.ecommerce.warehouse.service.InventoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReturnServiceTest {

    @Mock
    private ReturnRequestRepository returnRequestRepository;
    @Mock
    private RefundRepository refundRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderItemRepository orderItemRepository;
    @Mock
    private OrderStatusHistoryRepository historyRepository;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private PaymentGateway paymentGateway;
    @Mock
    private InventoryService inventoryService;
    @Mock
    private PricingService pricingService;
    @Mock
    private ProductRepository productRepository;

    private ReturnService returnService;

    @BeforeEach
    void setUp() {
        returnService = new ReturnService(returnRequestRepository, refundRepository, orderRepository, orderItemRepository,
                historyRepository, paymentRepository, paymentGateway, inventoryService, pricingService, productRepository);
        ReflectionTestUtils.setField(returnService, "returnWindowDays", 30L);
        lenient().when(returnRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(orderItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private Order deliveredOrder(Instant deliveredUpdatedAt) {
        return Order.builder().id(100L).customerId(1L).status(OrderStatus.DELIVERED)
                .subtotal(new BigDecimal("100.00")).discountAmount(BigDecimal.ZERO)
                .updatedAt(deliveredUpdatedAt).build();
    }

    private OrderItem activeItem(Order order) {
        return OrderItem.builder().id(5L).order(order).productId(10L).warehouseId(3L)
                .quantity(2).lineTotal(new BigDecimal("40.00")).status(OrderItemStatus.ACTIVE).build();
    }

    @Test
    void requestingAReturnMarksItemAwaitingDecision() {
        Order order = deliveredOrder(Instant.now());
        OrderItem item = activeItem(order);
        when(orderItemRepository.findById(5L)).thenReturn(Optional.of(item));

        ReturnRequest result = returnService.request(1L, 5L, "damaged");

        assertThat(result.getStatus()).isEqualTo(ReturnStatus.REQUESTED);
        assertThat(item.getStatus()).isEqualTo(OrderItemStatus.RETURN_REQUESTED);
    }

    @Test
    void rejectsReturnRequestFromNonOwner() {
        Order order = deliveredOrder(Instant.now());
        OrderItem item = activeItem(order);
        when(orderItemRepository.findById(5L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> returnService.request(999L, 5L, "not mine"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void rejectsReturnWhenOrderNotYetDelivered() {
        Order order = Order.builder().id(100L).customerId(1L).status(OrderStatus.SHIPPED).build();
        OrderItem item = activeItem(order);
        when(orderItemRepository.findById(5L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> returnService.request(1L, 5L, "too soon"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectsReturnAfterTheReturnWindowHasPassed() {
        Order order = deliveredOrder(Instant.now().minus(31, ChronoUnit.DAYS));
        OrderItem item = activeItem(order);
        when(orderItemRepository.findById(5L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> returnService.request(1L, 5L, "too late"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectsDuplicateReturnRequestOnSameItem() {
        Order order = deliveredOrder(Instant.now());
        OrderItem item = activeItem(order);
        item.setStatus(OrderItemStatus.RETURN_REQUESTED);
        when(orderItemRepository.findById(5L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> returnService.request(1L, 5L, "again"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void approvingRestocksInventoryAndProcessesFullRefund() {
        Order order = deliveredOrder(Instant.now());
        OrderItem item = activeItem(order);
        ReturnRequest returnRequest = ReturnRequest.builder().id(1L).orderItemId(5L).customerId(1L)
                .quantity(2).status(ReturnStatus.REQUESTED).build();
        Category category = Category.builder().id(9L).name("Cat").build();
        Product product = Product.builder().id(10L).category(category).build();
        Payment payment = Payment.builder().orderId(100L).amount(new BigDecimal("40.00"))
                .amountRefunded(BigDecimal.ZERO).status(PaymentStatus.CAPTURED).transactionRef("txn_1").build();

        when(returnRequestRepository.findById(1L)).thenReturn(Optional.of(returnRequest));
        when(orderItemRepository.findById(5L)).thenReturn(Optional.of(item));
        when(productRepository.findById(10L)).thenReturn(Optional.of(product));
        when(pricingService.computeTax(anyList(), any(), any())).thenReturn(BigDecimal.ZERO);
        when(refundRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.findByOrderId(100L)).thenReturn(Optional.of(payment));
        when(paymentGateway.refund(eq("txn_1"), any())).thenReturn(PaymentGatewayResult.success("rfnd_1"));
        when(orderItemRepository.findByOrderId(100L)).thenReturn(List.of(item));

        ReturnRequest result = returnService.approve(1L, 9L, Role.ADMIN, null);

        verify(inventoryService).restock(10L, 3L, 2);
        assertThat(result.getStatus()).isEqualTo(ReturnStatus.REFUNDED);
        assertThat(item.getStatus()).isEqualTo(OrderItemStatus.RETURNED);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.RETURNED);
    }

    @Test
    void staffCannotApproveReturnForAnotherWarehouse() {
        Order order = deliveredOrder(Instant.now());
        OrderItem item = activeItem(order);
        ReturnRequest returnRequest = ReturnRequest.builder().id(1L).orderItemId(5L).customerId(1L)
                .quantity(2).status(ReturnStatus.REQUESTED).build();
        when(returnRequestRepository.findById(1L)).thenReturn(Optional.of(returnRequest));
        when(orderItemRepository.findById(5L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> returnService.approve(1L, 9L, Role.WAREHOUSE_STAFF, 999L))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void rejectingReturnPutsItemBackToActive() {
        Order order = deliveredOrder(Instant.now());
        OrderItem item = activeItem(order);
        item.setStatus(OrderItemStatus.RETURN_REQUESTED);
        ReturnRequest returnRequest = ReturnRequest.builder().id(1L).orderItemId(5L).customerId(1L)
                .quantity(2).status(ReturnStatus.REQUESTED).build();
        when(returnRequestRepository.findById(1L)).thenReturn(Optional.of(returnRequest));
        when(orderItemRepository.findById(5L)).thenReturn(Optional.of(item));

        ReturnRequest result = returnService.reject(1L, 9L, Role.ADMIN, null);

        assertThat(result.getStatus()).isEqualTo(ReturnStatus.REJECTED);
        assertThat(item.getStatus()).isEqualTo(OrderItemStatus.ACTIVE);
    }

    @Test
    void cannotDecideAReturnThatWasAlreadyDecided() {
        ReturnRequest alreadyRejected = ReturnRequest.builder().id(1L).status(ReturnStatus.REJECTED).build();
        when(returnRequestRepository.findById(1L)).thenReturn(Optional.of(alreadyRejected));

        assertThatThrownBy(() -> returnService.approve(1L, 9L, Role.ADMIN, null))
                .isInstanceOf(ConflictException.class);
    }
}
