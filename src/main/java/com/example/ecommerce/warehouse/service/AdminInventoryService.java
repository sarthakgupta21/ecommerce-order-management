package com.example.ecommerce.warehouse.service;

import com.example.ecommerce.warehouse.model.InventoryItem;
import com.example.ecommerce.warehouse.model.Warehouse;
import com.example.ecommerce.warehouse.repo.InventoryItemRepository;
import com.example.ecommerce.warehouse.repo.WarehouseRepository;

import com.example.ecommerce.catalog.model.Product;
import com.example.ecommerce.catalog.repo.ProductRepository;
import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.common.exception.ResourceNotFoundException;
import com.example.ecommerce.warehouse.dto.InventoryAdjustmentRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Admin-facing stock corrections/inbound receiving. Deliberately a plain read-modify-write
 * (not the atomic conditional UPDATE used for customer checkout reservations) - admin stock
 * adjustments aren't a concurrency hot path, so the simpler approach is preferable here.
 */
@Service
public class AdminInventoryService {

    private final InventoryItemRepository inventoryItemRepository;
    private final ProductRepository productRepository;
    private final WarehouseRepository warehouseRepository;

    public AdminInventoryService(InventoryItemRepository inventoryItemRepository,
                                  ProductRepository productRepository,
                                  WarehouseRepository warehouseRepository) {
        this.inventoryItemRepository = inventoryItemRepository;
        this.productRepository = productRepository;
        this.warehouseRepository = warehouseRepository;
    }

    @Transactional(readOnly = true)
    public List<InventoryItem> findByProduct(Long productId) {
        return inventoryItemRepository.findByProductId(productId);
    }

    @Transactional(readOnly = true)
    public List<InventoryItem> findByWarehouse(Long warehouseId) {
        return inventoryItemRepository.findByWarehouseId(warehouseId);
    }

    @Transactional
    public InventoryItem adjust(InventoryAdjustmentRequest request) {
        Product product = productRepository.findById(request.productId())
                .orElseThrow(() -> ResourceNotFoundException.of("Product", request.productId()));
        Warehouse warehouse = warehouseRepository.findById(request.warehouseId())
                .orElseThrow(() -> ResourceNotFoundException.of("Warehouse", request.warehouseId()));

        InventoryItem item = inventoryItemRepository.findByProductIdAndWarehouseId(product.getId(), warehouse.getId())
                .orElseGet(() -> InventoryItem.builder().product(product).warehouse(warehouse).build());

        int newOnHand = item.getQuantityOnHand() + request.quantityDelta();
        if (newOnHand < item.getQuantityReserved()) {
            throw new ConflictException("Cannot reduce on-hand quantity below what's already reserved ("
                    + item.getQuantityReserved() + " units currently reserved)");
        }
        item.setQuantityOnHand(newOnHand);
        return inventoryItemRepository.save(item);
    }
}
