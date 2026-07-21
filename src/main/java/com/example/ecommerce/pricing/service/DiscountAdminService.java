package com.example.ecommerce.pricing.service;

import com.example.ecommerce.pricing.model.Discount;
import com.example.ecommerce.pricing.repo.DiscountRepository;

import com.example.ecommerce.common.exception.BadRequestException;
import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.common.exception.ResourceNotFoundException;
import com.example.ecommerce.pricing.dto.DiscountRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class DiscountAdminService {

    private final DiscountRepository discountRepository;

    public DiscountAdminService(DiscountRepository discountRepository) {
        this.discountRepository = discountRepository;
    }

    @Transactional(readOnly = true)
    public List<Discount> findAll() {
        return discountRepository.findAll();
    }

    @Transactional
    public Discount create(DiscountRequest request) {
        if (discountRepository.existsByCode(request.code())) {
            throw new ConflictException("Discount code already exists: " + request.code());
        }
        validateWindow(request);
        Discount discount = Discount.builder()
                .code(request.code())
                .type(request.type())
                .value(request.value())
                .minOrderValue(request.minOrderValue())
                .validFrom(request.validFrom())
                .validTo(request.validTo())
                .usageLimit(request.usageLimit())
                .perCustomerLimit(request.perCustomerLimit())
                .active(request.active() == null || request.active())
                .build();
        return discountRepository.save(discount);
    }

    @Transactional
    public Discount update(Long id, DiscountRequest request) {
        Discount discount = discountRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Discount", id));
        if (!discount.getCode().equals(request.code()) && discountRepository.existsByCode(request.code())) {
            throw new ConflictException("Discount code already exists: " + request.code());
        }
        validateWindow(request);
        discount.setCode(request.code());
        discount.setType(request.type());
        discount.setValue(request.value());
        discount.setMinOrderValue(request.minOrderValue());
        discount.setValidFrom(request.validFrom());
        discount.setValidTo(request.validTo());
        discount.setUsageLimit(request.usageLimit());
        discount.setPerCustomerLimit(request.perCustomerLimit());
        if (request.active() != null) {
            discount.setActive(request.active());
        }
        return discountRepository.save(discount);
    }

    private void validateWindow(DiscountRequest request) {
        if (!request.validTo().isAfter(request.validFrom())) {
            throw new BadRequestException("validTo must be after validFrom");
        }
    }
}
