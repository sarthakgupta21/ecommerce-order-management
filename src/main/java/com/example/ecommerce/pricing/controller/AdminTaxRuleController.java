package com.example.ecommerce.pricing.controller;

import com.example.ecommerce.pricing.service.TaxRuleAdminService;
import com.example.ecommerce.pricing.dto.TaxRuleRequest;
import com.example.ecommerce.pricing.dto.TaxRuleResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/tax-rules")
public class AdminTaxRuleController {

    private final TaxRuleAdminService taxRuleAdminService;

    public AdminTaxRuleController(TaxRuleAdminService taxRuleAdminService) {
        this.taxRuleAdminService = taxRuleAdminService;
    }

    @GetMapping
    public List<TaxRuleResponse> list() {
        return taxRuleAdminService.findAll().stream().map(TaxRuleResponse::from).toList();
    }

    @PutMapping
    public TaxRuleResponse upsert(@Valid @RequestBody TaxRuleRequest request) {
        return TaxRuleResponse.from(taxRuleAdminService.upsert(request));
    }
}
