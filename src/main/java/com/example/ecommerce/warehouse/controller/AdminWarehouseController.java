package com.example.ecommerce.warehouse.controller;

import com.example.ecommerce.warehouse.service.WarehouseService;
import com.example.ecommerce.warehouse.dto.WarehouseRequest;
import com.example.ecommerce.warehouse.dto.WarehouseResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/warehouses")
public class AdminWarehouseController {

    private final WarehouseService warehouseService;

    public AdminWarehouseController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @GetMapping
    public List<WarehouseResponse> list() {
        return warehouseService.findAll().stream().map(WarehouseResponse::from).toList();
    }

    @PostMapping
    public ResponseEntity<WarehouseResponse> create(@Valid @RequestBody WarehouseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(WarehouseResponse.from(warehouseService.create(request)));
    }

    @PutMapping("/{id}")
    public WarehouseResponse update(@PathVariable Long id, @Valid @RequestBody WarehouseRequest request) {
        return WarehouseResponse.from(warehouseService.update(id, request));
    }
}
