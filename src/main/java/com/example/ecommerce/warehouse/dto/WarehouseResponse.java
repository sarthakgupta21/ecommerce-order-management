package com.example.ecommerce.warehouse.dto;

import com.example.ecommerce.warehouse.model.Warehouse;

public record WarehouseResponse(Long id, String name, String location, boolean active) {
    public static WarehouseResponse from(Warehouse warehouse) {
        return new WarehouseResponse(warehouse.getId(), warehouse.getName(), warehouse.getLocation(), warehouse.isActive());
    }
}
