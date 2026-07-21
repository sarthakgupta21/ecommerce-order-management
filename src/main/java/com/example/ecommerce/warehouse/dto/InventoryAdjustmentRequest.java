package com.example.ecommerce.warehouse.dto;

import jakarta.validation.constraints.NotNull;

public record InventoryAdjustmentRequest(
        @NotNull Long productId,
        @NotNull Long warehouseId,
        @NotNull Integer quantityDelta
) {
}
