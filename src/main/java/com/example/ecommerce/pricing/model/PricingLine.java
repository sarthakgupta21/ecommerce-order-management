package com.example.ecommerce.pricing.model;

import java.math.BigDecimal;

/** One priced order line, as input to tax calculation: which category it falls under and its pre-tax subtotal. */
public record PricingLine(Long categoryId, BigDecimal lineSubtotal) {
}
