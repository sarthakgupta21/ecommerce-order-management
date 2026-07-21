package com.example.ecommerce.pricing.model;

import java.math.BigDecimal;

public record DiscountApplication(Discount discount, BigDecimal amount) {
}
