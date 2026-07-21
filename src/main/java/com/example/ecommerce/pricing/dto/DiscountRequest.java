package com.example.ecommerce.pricing.dto;

import com.example.ecommerce.pricing.model.DiscountType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;

public record DiscountRequest(
        @NotBlank String code,
        @NotNull DiscountType type,
        @NotNull @DecimalMin("0.01") BigDecimal value,
        @NotNull @DecimalMin("0.0") BigDecimal minOrderValue,
        @NotNull Instant validFrom,
        @NotNull Instant validTo,
        Integer usageLimit,
        Integer perCustomerLimit,
        Boolean active
) {
}
