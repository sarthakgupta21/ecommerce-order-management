package com.example.ecommerce.pricing.service;

import com.example.ecommerce.pricing.model.Discount;
import com.example.ecommerce.pricing.model.DiscountApplication;
import com.example.ecommerce.pricing.model.DiscountRedemption;
import com.example.ecommerce.pricing.model.DiscountType;
import com.example.ecommerce.pricing.model.PricingLine;
import com.example.ecommerce.pricing.model.TaxRule;
import com.example.ecommerce.pricing.repo.DiscountRedemptionRepository;
import com.example.ecommerce.pricing.repo.DiscountRepository;
import com.example.ecommerce.pricing.repo.TaxRuleRepository;

import com.example.ecommerce.common.exception.BadRequestException;
import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.common.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class PricingService {

    private final DiscountRepository discountRepository;
    private final DiscountRedemptionRepository discountRedemptionRepository;
    private final TaxRuleRepository taxRuleRepository;

    @Value("${app.order.default-tax-rate}")
    private BigDecimal defaultTaxRate;

    public PricingService(DiscountRepository discountRepository,
                           DiscountRedemptionRepository discountRedemptionRepository,
                           TaxRuleRepository taxRuleRepository) {
        this.discountRepository = discountRepository;
        this.discountRedemptionRepository = discountRedemptionRepository;
        this.taxRuleRepository = taxRuleRepository;
    }

    /** Validates a discount code against a checkout and computes the amount it would take off - does not redeem it yet. */
    @Transactional(readOnly = true)
    public DiscountApplication validateDiscount(String code, Long customerId, BigDecimal subtotal) {
        Discount discount = discountRepository.findByCode(code)
                .orElseThrow(() -> ResourceNotFoundException.of("Discount code", code));

        Instant now = Instant.now();
        if (!discount.isActive() || now.isBefore(discount.getValidFrom()) || now.isAfter(discount.getValidTo())) {
            throw new BadRequestException("Discount code is not currently valid: " + code);
        }
        if (subtotal.compareTo(discount.getMinOrderValue()) < 0) {
            throw new BadRequestException("Order subtotal does not meet the minimum of " + discount.getMinOrderValue()
                    + " required for discount " + code);
        }
        if (discount.getUsageLimit() != null
                && discountRedemptionRepository.countByDiscountId(discount.getId()) >= discount.getUsageLimit()) {
            throw new ConflictException("Discount code has reached its usage limit: " + code);
        }
        if (discount.getPerCustomerLimit() != null
                && discountRedemptionRepository.countByDiscountIdAndCustomerId(discount.getId(), customerId) >= discount.getPerCustomerLimit()) {
            throw new ConflictException("You have already used this discount code the maximum number of times: " + code);
        }

        BigDecimal amount = discount.getType() == DiscountType.PERCENTAGE
                ? subtotal.multiply(discount.getValue()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                : discount.getValue();
        if (amount.compareTo(subtotal) > 0) {
            amount = subtotal;
        }
        return new DiscountApplication(discount, amount);
    }

    @Transactional
    public void recordRedemption(Long discountId, Long customerId, Long orderId) {
        discountRedemptionRepository.save(DiscountRedemption.builder()
                .discountId(discountId)
                .customerId(customerId)
                .orderId(orderId)
                .build());
    }

    /** Tax per line at its category's rate (falling back to a global override, then the configured default), applied to the line's subtotal net of its proportional share of the order discount. */
    @Transactional(readOnly = true)
    public BigDecimal computeTax(List<PricingLine> lines, BigDecimal subtotal, BigDecimal discountAmount) {
        if (subtotal.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        Optional<TaxRule> globalOverride = taxRuleRepository.findByCategoryIdIsNull();
        BigDecimal defaultRate = globalOverride.map(TaxRule::getRate).orElse(defaultTaxRate);

        BigDecimal totalTax = BigDecimal.ZERO;
        for (PricingLine line : lines) {
            BigDecimal rate = taxRuleRepository.findByCategoryId(line.categoryId()).map(TaxRule::getRate).orElse(defaultRate);
            BigDecimal discountShare = discountAmount.multiply(line.lineSubtotal()).divide(subtotal, 10, RoundingMode.HALF_UP);
            BigDecimal taxableBase = line.lineSubtotal().subtract(discountShare);
            totalTax = totalTax.add(taxableBase.multiply(rate));
        }
        return totalTax.setScale(2, RoundingMode.HALF_UP);
    }
}
