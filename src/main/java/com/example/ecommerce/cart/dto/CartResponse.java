package com.example.ecommerce.cart.dto;

import com.example.ecommerce.cart.model.Cart;
import com.example.ecommerce.cart.model.CartStatus;

import java.math.BigDecimal;
import java.util.List;

public record CartResponse(
        Long id,
        CartStatus status,
        List<CartItemResponse> items,
        BigDecimal subtotal
) {
    public static CartResponse from(Cart cart, List<CartItemResponse> items) {
        BigDecimal subtotal = items.stream().map(CartItemResponse::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CartResponse(cart.getId(), cart.getStatus(), items, subtotal);
    }
}
