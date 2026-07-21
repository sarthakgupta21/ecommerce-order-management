package com.example.ecommerce.cart.controller;

import com.example.ecommerce.cart.model.Cart;
import com.example.ecommerce.cart.service.CartService;
import com.example.ecommerce.cart.dto.AddCartItemRequest;
import com.example.ecommerce.cart.dto.CartItemResponse;
import com.example.ecommerce.cart.dto.CartResponse;
import com.example.ecommerce.cart.dto.UpdateCartItemRequest;
import com.example.ecommerce.user.model.AppUserDetails;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public CartResponse getCart(@AuthenticationPrincipal AppUserDetails principal) {
        Cart cart = cartService.getOrCreateActiveCart(principal.getUserId());
        return toResponse(cart);
    }

    @PostMapping("/items")
    public CartResponse addItem(@AuthenticationPrincipal AppUserDetails principal,
                                 @Valid @RequestBody AddCartItemRequest request) {
        Cart cart = cartService.addItem(principal.getUserId(), request.productId(), request.quantity());
        return toResponse(cart);
    }

    @PutMapping("/items/{productId}")
    public CartResponse updateItem(@AuthenticationPrincipal AppUserDetails principal,
                                    @PathVariable Long productId,
                                    @Valid @RequestBody UpdateCartItemRequest request) {
        Cart cart = cartService.updateItemQuantity(principal.getUserId(), productId, request.quantity());
        return toResponse(cart);
    }

    @DeleteMapping("/items/{productId}")
    public ResponseEntity<Void> removeItem(@AuthenticationPrincipal AppUserDetails principal, @PathVariable Long productId) {
        cartService.removeItem(principal.getUserId(), productId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> clear(@AuthenticationPrincipal AppUserDetails principal) {
        cartService.clear(principal.getUserId());
        return ResponseEntity.noContent().build();
    }

    private CartResponse toResponse(Cart cart) {
        var items = cartService.getItems(cart.getId()).stream().map(CartItemResponse::from).toList();
        return CartResponse.from(cart, items);
    }
}
