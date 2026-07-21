package com.example.ecommerce.warehouse.controller;

import com.example.ecommerce.warehouse.service.AdminInventoryService;
import com.example.ecommerce.warehouse.dto.InventoryAdjustmentRequest;
import com.example.ecommerce.warehouse.dto.InventoryItemResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/inventory")
public class AdminInventoryController {

    private final AdminInventoryService adminInventoryService;

    public AdminInventoryController(AdminInventoryService adminInventoryService) {
        this.adminInventoryService = adminInventoryService;
    }

    @GetMapping("/by-product/{productId}")
    public List<InventoryItemResponse> byProduct(@PathVariable Long productId) {
        return adminInventoryService.findByProduct(productId).stream().map(InventoryItemResponse::from).toList();
    }

    @GetMapping("/by-warehouse/{warehouseId}")
    public List<InventoryItemResponse> byWarehouse(@PathVariable Long warehouseId) {
        return adminInventoryService.findByWarehouse(warehouseId).stream().map(InventoryItemResponse::from).toList();
    }

    /** Positive delta = inbound stock receipt; negative delta = correction/write-off. */
    @PostMapping("/adjust")
    public InventoryItemResponse adjust(@Valid @RequestBody InventoryAdjustmentRequest request) {
        return InventoryItemResponse.from(adminInventoryService.adjust(request));
    }
}
