package com.example.ecommerce.order.repo;

import com.example.ecommerce.order.model.OrderItem;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findByOrderId(Long orderId);

    Optional<OrderItem> findByIdAndOrderId(Long id, Long orderId);

    List<OrderItem> findByShipmentId(Long shipmentId);
}
