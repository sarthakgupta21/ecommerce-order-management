package com.example.ecommerce.pricing.dto;

import com.example.ecommerce.pricing.model.Discount;
import com.example.ecommerce.pricing.model.DiscountType;

import java.math.BigDecimal;
import java.time.Instant;

public record DiscountResponse(
        Long id,
        String code,
        DiscountType type,
        BigDecimal value,
        BigDecimal minOrderValue,
        Instant validFrom,
        Instant validTo,
        Integer usageLimit,
        Integer perCustomerLimit,
        boolean active
) {
    public static DiscountResponse from(Discount discount) {
        return new DiscountResponse(
                discount.getId(), discount.getCode(), discount.getType(), discount.getValue(),
                discount.getMinOrderValue(), discount.getValidFrom(), discount.getValidTo(),
                discount.getUsageLimit(), discount.getPerCustomerLimit(), discount.isActive()
        );
    }
}
