package com.example.ecommerce.order.dto;

import jakarta.validation.constraints.NotBlank;

public record CheckoutRequest(
        @NotBlank String shippingAddress,
        String discountCode,
        String paymentMethod
) {
}
