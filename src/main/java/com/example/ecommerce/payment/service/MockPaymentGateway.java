package com.example.ecommerce.payment.service;

import com.example.ecommerce.payment.model.PaymentGatewayResult;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Stands in for a real PSP integration (Stripe/Razorpay/etc.), which is out of scope for this
 * assignment. Succeeds unless the payment method is the sentinel value "SIMULATE_FAILURE",
 * which lets tests deterministically exercise the payment-failure/order-cancellation path
 * without relying on randomness.
 */
@Component
public class MockPaymentGateway implements PaymentGateway {

    private static final String FAILURE_SENTINEL = "SIMULATE_FAILURE";

    @Override
    public PaymentGatewayResult charge(BigDecimal amount, String method) {
        if (FAILURE_SENTINEL.equalsIgnoreCase(method)) {
            return PaymentGatewayResult.failure("Card declined by issuing bank");
        }
        return PaymentGatewayResult.success("txn_" + UUID.randomUUID());
    }

    @Override
    public PaymentGatewayResult refund(String originalTransactionRef, BigDecimal amount) {
        return PaymentGatewayResult.success("rfnd_" + UUID.randomUUID());
    }
}
