package com.example.ecommerce.warehouse.service;

import com.example.ecommerce.warehouse.model.Warehouse;
import com.example.ecommerce.warehouse.repo.WarehouseRepository;

import com.example.ecommerce.common.exception.ResourceNotFoundException;
import com.example.ecommerce.warehouse.dto.WarehouseRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class WarehouseService {

    private final WarehouseRepository warehouseRepository;

    public WarehouseService(WarehouseRepository warehouseRepository) {
        this.warehouseRepository = warehouseRepository;
    }

    @Transactional(readOnly = true)
    public List<Warehouse> findAll() {
        return warehouseRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Warehouse findById(Long id) {
        return warehouseRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Warehouse", id));
    }

    @Transactional
    public Warehouse create(WarehouseRequest request) {
        Warehouse warehouse = Warehouse.builder()
                .name(request.name())
                .location(request.location())
                .active(request.active() == null || request.active())
                .build();
        return warehouseRepository.save(warehouse);
    }

    @Transactional
    public Warehouse update(Long id, WarehouseRequest request) {
        Warehouse warehouse = findById(id);
        warehouse.setName(request.name());
        warehouse.setLocation(request.location());
        if (request.active() != null) {
            warehouse.setActive(request.active());
        }
        return warehouseRepository.save(warehouse);
    }
}
