package com.example.ecommerce.pricing.repo;

import com.example.ecommerce.pricing.model.DiscountRedemption;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DiscountRedemptionRepository extends JpaRepository<DiscountRedemption, Long> {

    long countByDiscountId(Long discountId);

    long countByDiscountIdAndCustomerId(Long discountId, Long customerId);
}
