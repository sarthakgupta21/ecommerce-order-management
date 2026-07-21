package com.example.ecommerce.warehouse.repo;

import com.example.ecommerce.warehouse.model.Warehouse;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {

    List<Warehouse> findByActiveTrue();
}
