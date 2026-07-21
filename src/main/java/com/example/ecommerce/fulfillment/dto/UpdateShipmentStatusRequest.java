package com.example.ecommerce.fulfillment.dto;

import com.example.ecommerce.fulfillment.model.ShipmentStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateShipmentStatusRequest(@NotNull ShipmentStatus status) {
}
