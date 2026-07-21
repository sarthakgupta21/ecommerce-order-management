package com.example.ecommerce.order.dto;

import com.example.ecommerce.order.OrderItem;
import com.example.ecommerce.order.OrderItemStatus;

import java.math.BigDecimal;

public record OrderItemResponse(
        Long id,
        Long productId,
        String sku,
        String name,
        Long warehouseId,
        BigDecimal unitPrice,
        int quantity,
        BigDecimal lineTotal,
        OrderItemStatus status
) {
    public static OrderItemResponse from(OrderItem item) {
        return new OrderItemResponse(
                item.getId(), item.getProductId(), item.getProductSkuSnapshot(), item.getProductNameSnapshot(),
                item.getWarehouseId(), item.getUnitPriceSnapshot(), item.getQuantity(), item.getLineTotal(), item.getStatus()
        );
    }
}
