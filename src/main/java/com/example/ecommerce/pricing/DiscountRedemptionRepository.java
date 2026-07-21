package com.example.ecommerce.pricing;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DiscountRedemptionRepository extends JpaRepository<DiscountRedemption, Long> {

    long countByDiscountId(Long discountId);

    long countByDiscountIdAndCustomerId(Long discountId, Long customerId);
}
