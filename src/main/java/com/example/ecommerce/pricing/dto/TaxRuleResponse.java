package com.example.ecommerce.pricing.dto;

import com.example.ecommerce.pricing.model.TaxRule;

import java.math.BigDecimal;

public record TaxRuleResponse(Long id, Long categoryId, BigDecimal rate) {
    public static TaxRuleResponse from(TaxRule taxRule) {
        return new TaxRuleResponse(taxRule.getId(), taxRule.getCategoryId(), taxRule.getRate());
    }
}
