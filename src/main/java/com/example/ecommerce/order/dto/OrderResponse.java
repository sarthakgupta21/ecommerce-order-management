package com.example.ecommerce.order.dto;

import com.example.ecommerce.order.model.Order;
import com.example.ecommerce.order.model.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(
        Long id,
        OrderStatus status,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        String shippingAddress,
        List<OrderItemResponse> items,
        List<OrderStatusHistoryResponse> history,
        Instant createdAt
) {
    public static OrderResponse from(Order order, List<OrderItemResponse> items, List<OrderStatusHistoryResponse> history) {
        return new OrderResponse(
                order.getId(), order.getStatus(), order.getSubtotal(), order.getDiscountAmount(), order.getTaxAmount(),
                order.getTotalAmount(), order.getShippingAddress(), items, history, order.getCreatedAt()
        );
    }
}
