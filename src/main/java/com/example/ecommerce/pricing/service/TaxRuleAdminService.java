package com.example.ecommerce.pricing.service;

import com.example.ecommerce.pricing.model.TaxRule;
import com.example.ecommerce.pricing.repo.TaxRuleRepository;

import com.example.ecommerce.pricing.dto.TaxRuleRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TaxRuleAdminService {

    private final TaxRuleRepository taxRuleRepository;

    public TaxRuleAdminService(TaxRuleRepository taxRuleRepository) {
        this.taxRuleRepository = taxRuleRepository;
    }

    @Transactional(readOnly = true)
    public List<TaxRule> findAll() {
        return taxRuleRepository.findAll();
    }

    /** Upserts the rate for a category (or the global default when categoryId is null). */
    @Transactional
    public TaxRule upsert(TaxRuleRequest request) {
        TaxRule taxRule = (request.categoryId() == null
                ? taxRuleRepository.findByCategoryIdIsNull()
                : taxRuleRepository.findByCategoryId(request.categoryId()))
                .orElseGet(() -> TaxRule.builder().categoryId(request.categoryId()).build());
        taxRule.setRate(request.rate());
        return taxRuleRepository.save(taxRule);
    }
}
