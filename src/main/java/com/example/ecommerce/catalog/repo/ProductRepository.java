package com.example.ecommerce.catalog.repo;

import com.example.ecommerce.catalog.model.Product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Page<Product> findByActiveTrue(Pageable pageable);

    Page<Product> findByCategoryIdAndActiveTrue(Long categoryId, Pageable pageable);

    boolean existsBySku(String sku);

    boolean existsByCategoryId(Long categoryId);
}
