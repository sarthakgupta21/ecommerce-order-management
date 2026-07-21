package com.example.ecommerce.catalog.repo;

import com.example.ecommerce.catalog.model.Category;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Long> {
}
