package com.example.ecommerce.warehouse.dto;

import jakarta.validation.constraints.NotBlank;

public record WarehouseRequest(
        @NotBlank String name,
        String location,
        Boolean active
) {
}
