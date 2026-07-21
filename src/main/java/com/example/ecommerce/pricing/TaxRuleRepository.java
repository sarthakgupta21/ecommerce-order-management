package com.example.ecommerce.pricing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TaxRuleRepository extends JpaRepository<TaxRule, Long> {

    Optional<TaxRule> findByCategoryId(Long categoryId);

    Optional<TaxRule> findByCategoryIdIsNull();

    List<TaxRule> findAll();
}
