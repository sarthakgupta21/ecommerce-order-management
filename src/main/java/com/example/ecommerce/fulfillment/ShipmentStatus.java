package com.example.ecommerce.fulfillment;

public enum ShipmentStatus {
    /** Created by the async fulfillment-routing listener; awaiting warehouse staff action. */
    PENDING,
    PACKED,
    SHIPPED,
    DELIVERED
}
