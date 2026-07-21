package com.example.ecommerce.payment;

import com.example.ecommerce.common.exception.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Thrown after the order/payment/inventory-release state for a failed charge has already been
 * committed - callers must configure {@code noRollbackFor} on the surrounding transaction so
 * that committed compensating state isn't undone by this exception propagating.
 */
public class PaymentFailedException extends ApiException {

    public PaymentFailedException(String reason) {
        super(HttpStatus.PAYMENT_REQUIRED, "Payment failed: " + reason);
    }
}
