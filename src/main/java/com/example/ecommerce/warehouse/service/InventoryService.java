package com.example.ecommerce.warehouse.service;

import com.example.ecommerce.warehouse.model.InventoryItem;
import com.example.ecommerce.warehouse.model.WarehouseAllocation;
import com.example.ecommerce.warehouse.repo.InventoryItemRepository;

import com.example.ecommerce.common.exception.ConflictException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class InventoryService {

    private final InventoryItemRepository inventoryItemRepository;

    public InventoryService(InventoryItemRepository inventoryItemRepository) {
        this.inventoryItemRepository = inventoryItemRepository;
    }

    /**
     * Reserves {@code quantity} units of a product, splitting across warehouses (most-available
     * first) if no single warehouse can cover it alone. Runs inside the caller's transaction
     * (typically checkout): if full allocation isn't possible, throws and every reservation this
     * method already made rolls back along with the rest of the checkout - nothing is left
     * partially reserved.
     */
    @Transactional
    public List<WarehouseAllocation> reserveAcrossWarehouses(Long productId, int quantity) {
        List<InventoryItem> candidates = inventoryItemRepository.findAvailableForProductOrderedByAvailability(productId);

        List<WarehouseAllocation> allocations = new ArrayList<>();
        int remaining = quantity;

        for (InventoryItem candidate : candidates) {
            if (remaining <= 0) {
                break;
            }
            int attempt = Math.min(remaining, candidate.getQuantityAvailable());
            if (attempt <= 0) {
                continue;
            }
            int updated = inventoryItemRepository.tryReserve(productId, candidate.getWarehouse().getId(), attempt);
            if (updated > 0) {
                allocations.add(new WarehouseAllocation(candidate.getWarehouse().getId(), attempt));
                remaining -= attempt;
            }
            // updated == 0 means a concurrent request beat us to this warehouse's stock between
            // our read and our attempted reserve; simply move on to the next candidate warehouse.
        }

        if (remaining > 0) {
            throw new ConflictException("Insufficient stock for product " + productId
                    + ": requested " + quantity + ", could only reserve " + (quantity - remaining));
        }

        return allocations;
    }

    /** Releases previously-made reservations, e.g. on payment failure or order cancellation. */
    @Transactional
    public void release(Long productId, Long warehouseId, int quantity) {
        int updated = inventoryItemRepository.release(productId, warehouseId, quantity);
        if (updated == 0) {
            throw new IllegalStateException(
                    "Failed to release reservation for product " + productId + " at warehouse " + warehouseId
                            + " - reserved quantity would go negative, indicating an inventory bookkeeping bug");
        }
    }

    /** Consumes a reservation as goods physically ship out. */
    @Transactional
    public void commitShipment(Long productId, Long warehouseId, int quantity) {
        int updated = inventoryItemRepository.commitShipment(productId, warehouseId, quantity);
        if (updated == 0) {
            throw new IllegalStateException(
                    "Failed to commit shipment for product " + productId + " at warehouse " + warehouseId
                            + " - on-hand/reserved quantities are inconsistent with the shipment being fulfilled");
        }
    }

    /** Restocks on-hand quantity (e.g. an approved return being received back into a warehouse). */
    @Transactional
    public void restock(Long productId, Long warehouseId, int quantity) {
        int updated = inventoryItemRepository.restock(productId, warehouseId, quantity);
        if (updated == 0) {
            throw new IllegalStateException(
                    "No inventory row for product " + productId + " at warehouse " + warehouseId + " to restock");
        }
    }
}
