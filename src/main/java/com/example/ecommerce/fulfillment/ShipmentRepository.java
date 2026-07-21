package com.example.ecommerce.fulfillment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    List<Shipment> findByOrderId(Long orderId);

    Optional<Shipment> findByOrderIdAndWarehouseId(Long orderId, Long warehouseId);

    List<Shipment> findByWarehouseIdAndStatusNot(Long warehouseId, ShipmentStatus status);
}
