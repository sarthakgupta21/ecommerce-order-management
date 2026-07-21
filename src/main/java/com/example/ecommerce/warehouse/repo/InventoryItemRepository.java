package com.example.ecommerce.warehouse.repo;

import com.example.ecommerce.warehouse.model.InventoryItem;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, Long> {

    Optional<InventoryItem> findByProductIdAndWarehouseId(Long productId, Long warehouseId);

    List<InventoryItem> findByProductId(Long productId);

    List<InventoryItem> findByWarehouseId(Long warehouseId);

    /** Total sellable quantity for a product across all active warehouses - a soft check for cart UX, not a reservation. */
    @Query("""
            SELECT COALESCE(SUM(i.quantityOnHand - i.quantityReserved), 0) FROM InventoryItem i
            WHERE i.product.id = :productId AND i.warehouse.active = true
            """)
    int totalAvailable(@Param("productId") Long productId);

    /**
     * Warehouses currently stocking this product, ordered by available quantity (on-hand minus
     * reserved) descending, restricted to active warehouses. Used to decide fulfillment order
     * when reserving stock for a checkout line.
     */
    @Query("""
            SELECT i FROM InventoryItem i
            WHERE i.product.id = :productId AND i.warehouse.active = true
            ORDER BY (i.quantityOnHand - i.quantityReserved) DESC
            """)
    List<InventoryItem> findAvailableForProductOrderedByAvailability(@Param("productId") Long productId);

    /**
     * Atomically reserves {@code quantity} units at this (product, warehouse) if and only if
     * enough is currently available. A single conditional UPDATE means no read-then-write race:
     * concurrent callers each get an all-or-nothing outcome from the database itself, so the
     * same unit can never be reserved twice. Returns the number of rows updated (0 means the
     * warehouse didn't have enough available stock at the moment of the call).
     */
    @Modifying
    @Transactional
    @Query("""
            UPDATE InventoryItem i
            SET i.quantityReserved = i.quantityReserved + :quantity
            WHERE i.product.id = :productId AND i.warehouse.id = :warehouseId
              AND (i.quantityOnHand - i.quantityReserved) >= :quantity
            """)
    int tryReserve(@Param("productId") Long productId, @Param("warehouseId") Long warehouseId,
                    @Param("quantity") int quantity);

    /** Releases a previously-made reservation (order cancelled / payment failed before shipment). */
    @Modifying
    @Transactional
    @Query("""
            UPDATE InventoryItem i
            SET i.quantityReserved = i.quantityReserved - :quantity
            WHERE i.product.id = :productId AND i.warehouse.id = :warehouseId
              AND i.quantityReserved >= :quantity
            """)
    int release(@Param("productId") Long productId, @Param("warehouseId") Long warehouseId,
                @Param("quantity") int quantity);

    /**
     * Consumes a reservation as the goods physically leave the warehouse: on-hand and reserved
     * both drop by {@code quantity}. Called when a shipment transitions to SHIPPED.
     */
    @Modifying
    @Transactional
    @Query("""
            UPDATE InventoryItem i
            SET i.quantityOnHand = i.quantityOnHand - :quantity,
                i.quantityReserved = i.quantityReserved - :quantity
            WHERE i.product.id = :productId AND i.warehouse.id = :warehouseId
              AND i.quantityOnHand >= :quantity AND i.quantityReserved >= :quantity
            """)
    int commitShipment(@Param("productId") Long productId, @Param("warehouseId") Long warehouseId,
                        @Param("quantity") int quantity);

    /** Restocks on-hand quantity (admin inbound stock, or a return being received back). */
    @Modifying
    @Transactional
    @Query("""
            UPDATE InventoryItem i
            SET i.quantityOnHand = i.quantityOnHand + :quantity
            WHERE i.product.id = :productId AND i.warehouse.id = :warehouseId
            """)
    int restock(@Param("productId") Long productId, @Param("warehouseId") Long warehouseId,
                @Param("quantity") int quantity);
}
