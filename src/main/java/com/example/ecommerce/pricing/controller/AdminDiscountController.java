package com.example.ecommerce.pricing.controller;

import com.example.ecommerce.pricing.service.DiscountAdminService;
import com.example.ecommerce.pricing.dto.DiscountRequest;
import com.example.ecommerce.pricing.dto.DiscountResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/discounts")
public class AdminDiscountController {

    private final DiscountAdminService discountAdminService;

    public AdminDiscountController(DiscountAdminService discountAdminService) {
        this.discountAdminService = discountAdminService;
    }

    @GetMapping
    public List<DiscountResponse> list() {
        return discountAdminService.findAll().stream().map(DiscountResponse::from).toList();
    }

    @PostMapping
    public ResponseEntity<DiscountResponse> create(@Valid @RequestBody DiscountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(DiscountResponse.from(discountAdminService.create(request)));
    }

    @PutMapping("/{id}")
    public DiscountResponse update(@PathVariable Long id, @Valid @RequestBody DiscountRequest request) {
        return DiscountResponse.from(discountAdminService.update(id, request));
    }
}
