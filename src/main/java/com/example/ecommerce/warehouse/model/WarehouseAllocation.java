package com.example.ecommerce.warehouse.model;

/** One line of a fulfillment plan: {@code quantity} units of a product reserved at {@code warehouseId}. */
public record WarehouseAllocation(Long warehouseId, int quantity) {
}
