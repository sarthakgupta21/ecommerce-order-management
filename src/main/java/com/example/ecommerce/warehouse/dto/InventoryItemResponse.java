package com.example.ecommerce.warehouse.dto;

import com.example.ecommerce.warehouse.model.InventoryItem;

public record InventoryItemResponse(
        Long id,
        Long productId,
        String productSku,
        Long warehouseId,
        String warehouseName,
        int quantityOnHand,
        int quantityReserved,
        int quantityAvailable
) {
    public static InventoryItemResponse from(InventoryItem item) {
        return new InventoryItemResponse(
                item.getId(),
                item.getProduct().getId(),
                item.getProduct().getSku(),
                item.getWarehouse().getId(),
                item.getWarehouse().getName(),
                item.getQuantityOnHand(),
                item.getQuantityReserved(),
                item.getQuantityAvailable()
        );
    }
}
