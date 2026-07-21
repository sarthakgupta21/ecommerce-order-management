package com.example.ecommerce.payment.service;

import com.example.ecommerce.payment.model.PaymentGatewayResult;

import java.math.BigDecimal;

/** Seam for a real payment service provider integration - out of scope here, so only a mock implementation exists. */
public interface PaymentGateway {

    PaymentGatewayResult charge(BigDecimal amount, String method);

    PaymentGatewayResult refund(String originalTransactionRef, BigDecimal amount);
}
