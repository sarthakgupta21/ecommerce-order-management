package com.example.ecommerce.fulfillment.dto;

import com.example.ecommerce.fulfillment.model.Shipment;
import com.example.ecommerce.fulfillment.model.ShipmentStatus;

import java.time.Instant;

public record ShipmentResponse(
        Long id,
        Long orderId,
        Long warehouseId,
        ShipmentStatus status,
        String trackingNumber,
        Instant packedAt,
        Instant shippedAt,
        Instant deliveredAt
) {
    public static ShipmentResponse from(Shipment shipment) {
        return new ShipmentResponse(
                shipment.getId(), shipment.getOrderId(), shipment.getWarehouseId(), shipment.getStatus(),
                shipment.getTrackingNumber(), shipment.getPackedAt(), shipment.getShippedAt(), shipment.getDeliveredAt()
        );
    }
}
