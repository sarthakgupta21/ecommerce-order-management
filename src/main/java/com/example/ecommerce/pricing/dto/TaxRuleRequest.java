package com.example.ecommerce.pricing.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** {@code categoryId == null} sets the global default-rate override. */
public record TaxRuleRequest(
        Long categoryId,
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal rate
) {
}
