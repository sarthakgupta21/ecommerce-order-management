package com.example.ecommerce.order.dto;

import com.example.ecommerce.order.model.OrderStatus;
import com.example.ecommerce.order.model.OrderStatusHistory;

import java.time.Instant;

public record OrderStatusHistoryResponse(OrderStatus fromStatus, OrderStatus toStatus, Instant changedAt, String notes) {
    public static OrderStatusHistoryResponse from(OrderStatusHistory history) {
        return new OrderStatusHistoryResponse(history.getFromStatus(), history.getToStatus(), history.getChangedAt(), history.getNotes());
    }
}
