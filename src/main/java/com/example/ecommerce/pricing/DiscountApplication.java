package com.example.ecommerce.pricing;

import java.math.BigDecimal;

public record DiscountApplication(Discount discount, BigDecimal amount) {
}
