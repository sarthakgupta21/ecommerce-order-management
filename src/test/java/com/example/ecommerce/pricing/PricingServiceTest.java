package com.example.ecommerce.pricing;

import com.example.ecommerce.pricing.model.Discount;
import com.example.ecommerce.pricing.model.DiscountApplication;
import com.example.ecommerce.pricing.model.DiscountType;
import com.example.ecommerce.pricing.model.PricingLine;
import com.example.ecommerce.pricing.model.TaxRule;
import com.example.ecommerce.pricing.repo.DiscountRedemptionRepository;
import com.example.ecommerce.pricing.repo.DiscountRepository;
import com.example.ecommerce.pricing.repo.TaxRuleRepository;
import com.example.ecommerce.pricing.service.PricingService;

import com.example.ecommerce.common.exception.BadRequestException;
import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PricingServiceTest {

    @Mock
    private DiscountRepository discountRepository;
    @Mock
    private DiscountRedemptionRepository discountRedemptionRepository;
    @Mock
    private TaxRuleRepository taxRuleRepository;

    private PricingService pricingService;

    @BeforeEach
    void setUp() {
        pricingService = new PricingService(discountRepository, discountRedemptionRepository, taxRuleRepository);
        ReflectionTestUtils.setField(pricingService, "defaultTaxRate", new BigDecimal("0.18"));
    }

    private Discount activeDiscount(DiscountType type, BigDecimal value) {
        return Discount.builder()
                .id(1L).code("SAVE").type(type).value(value)
                .minOrderValue(BigDecimal.ZERO)
                .validFrom(Instant.now().minus(1, ChronoUnit.DAYS))
                .validTo(Instant.now().plus(1, ChronoUnit.DAYS))
                .active(true)
                .build();
    }

    @Test
    void appliesPercentageDiscountCorrectly() {
        when(discountRepository.findByCode("SAVE")).thenReturn(Optional.of(activeDiscount(DiscountType.PERCENTAGE, new BigDecimal("10"))));

        DiscountApplication result = pricingService.validateDiscount("SAVE", 1L, new BigDecimal("100.00"));

        assertThat(result.amount()).isEqualByComparingTo("10.00");
    }

    @Test
    void capsDiscountAmountAtSubtotalSoItCanNeverGoNegative() {
        when(discountRepository.findByCode("SAVE")).thenReturn(Optional.of(activeDiscount(DiscountType.FIXED_AMOUNT, new BigDecimal("500"))));

        DiscountApplication result = pricingService.validateDiscount("SAVE", 1L, new BigDecimal("50.00"));

        assertThat(result.amount()).isEqualByComparingTo("50.00");
    }

    @Test
    void rejectsUnknownDiscountCode() {
        when(discountRepository.findByCode("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> pricingService.validateDiscount("NOPE", 1L, BigDecimal.TEN))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsExpiredDiscount() {
        Discount expired = activeDiscount(DiscountType.PERCENTAGE, BigDecimal.TEN);
        expired.setValidTo(Instant.now().minus(1, ChronoUnit.DAYS));
        when(discountRepository.findByCode("SAVE")).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> pricingService.validateDiscount("SAVE", 1L, BigDecimal.TEN))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsWhenBelowMinimumOrderValue() {
        Discount discount = activeDiscount(DiscountType.PERCENTAGE, BigDecimal.TEN);
        discount.setMinOrderValue(new BigDecimal("100.00"));
        when(discountRepository.findByCode("SAVE")).thenReturn(Optional.of(discount));

        assertThatThrownBy(() -> pricingService.validateDiscount("SAVE", 1L, new BigDecimal("50.00")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsWhenGlobalUsageLimitReached() {
        Discount discount = activeDiscount(DiscountType.PERCENTAGE, BigDecimal.TEN);
        discount.setUsageLimit(5);
        when(discountRepository.findByCode("SAVE")).thenReturn(Optional.of(discount));
        when(discountRedemptionRepository.countByDiscountId(1L)).thenReturn(5L);

        assertThatThrownBy(() -> pricingService.validateDiscount("SAVE", 1L, BigDecimal.TEN))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectsWhenPerCustomerLimitReached() {
        Discount discount = activeDiscount(DiscountType.PERCENTAGE, BigDecimal.TEN);
        discount.setPerCustomerLimit(1);
        when(discountRepository.findByCode("SAVE")).thenReturn(Optional.of(discount));
        when(discountRedemptionRepository.countByDiscountIdAndCustomerId(1L, 42L)).thenReturn(1L);

        assertThatThrownBy(() -> pricingService.validateDiscount("SAVE", 42L, BigDecimal.TEN))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void computesTaxAtCategoryRateWhenOneIsConfigured() {
        when(taxRuleRepository.findByCategoryIdIsNull()).thenReturn(Optional.empty());
        when(taxRuleRepository.findByCategoryId(7L)).thenReturn(Optional.of(TaxRule.builder().categoryId(7L).rate(new BigDecimal("0.05")).build()));

        BigDecimal tax = pricingService.computeTax(List.of(new PricingLine(7L, new BigDecimal("100.00"))), new BigDecimal("100.00"), BigDecimal.ZERO);

        assertThat(tax).isEqualByComparingTo("5.00");
    }

    @Test
    void fallsBackToConfiguredDefaultRateWhenNoRuleMatches() {
        when(taxRuleRepository.findByCategoryIdIsNull()).thenReturn(Optional.empty());
        when(taxRuleRepository.findByCategoryId(any())).thenReturn(Optional.empty());

        BigDecimal tax = pricingService.computeTax(List.of(new PricingLine(99L, new BigDecimal("100.00"))), new BigDecimal("100.00"), BigDecimal.ZERO);

        assertThat(tax).isEqualByComparingTo("18.00");
    }

    @Test
    void proratesDiscountAcrossLinesBeforeTaxingEachLine() {
        when(taxRuleRepository.findByCategoryIdIsNull()).thenReturn(Optional.empty());
        when(taxRuleRepository.findByCategoryId(any())).thenReturn(Optional.empty());

        // Two equal 50/50 lines, 20 discount total -> each line taxed on 40 at 18% = 7.20 * 2 = 14.40
        BigDecimal tax = pricingService.computeTax(
                List.of(new PricingLine(1L, new BigDecimal("50.00")), new PricingLine(2L, new BigDecimal("50.00"))),
                new BigDecimal("100.00"), new BigDecimal("20.00"));

        assertThat(tax).isEqualByComparingTo("14.40");
    }
}
