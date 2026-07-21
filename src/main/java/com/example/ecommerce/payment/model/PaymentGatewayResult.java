package com.example.ecommerce.payment.model;

public record PaymentGatewayResult(boolean success, String transactionRef, String failureReason) {

    public static PaymentGatewayResult success(String transactionRef) {
        return new PaymentGatewayResult(true, transactionRef, null);
    }

    public static PaymentGatewayResult failure(String reason) {
        return new PaymentGatewayResult(false, null, reason);
    }
}
