package com.example.ecommerce.order.controller;

import com.example.ecommerce.order.service.CheckoutService;
import com.example.ecommerce.order.model.Order;
import com.example.ecommerce.order.service.OrderService;
import com.example.ecommerce.order.dto.CheckoutRequest;
import com.example.ecommerce.order.dto.OrderItemResponse;
import com.example.ecommerce.order.dto.OrderResponse;
import com.example.ecommerce.order.dto.OrderStatusHistoryResponse;
import com.example.ecommerce.user.model.AppUserDetails;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final CheckoutService checkoutService;
    private final OrderService orderService;

    public OrderController(CheckoutService checkoutService, OrderService orderService) {
        this.checkoutService = checkoutService;
        this.orderService = orderService;
    }

    @PostMapping("/checkout")
    public ResponseEntity<OrderResponse> checkout(@AuthenticationPrincipal AppUserDetails principal,
                                                    @Valid @RequestBody CheckoutRequest request) {
        Order order = checkoutService.checkout(principal.getUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(order));
    }

    @GetMapping
    public Page<OrderResponse> list(@AuthenticationPrincipal AppUserDetails principal, Pageable pageable) {
        return orderService.listForCustomer(principal.getUserId(), pageable).map(this::toResponse);
    }

    @GetMapping("/{id}")
    public OrderResponse get(@AuthenticationPrincipal AppUserDetails principal, @PathVariable Long id) {
        return toResponse(orderService.getForCustomer(principal.getUserId(), id));
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(@AuthenticationPrincipal AppUserDetails principal, @PathVariable Long id) {
        return toResponse(orderService.cancel(principal.getUserId(), id));
    }

    private OrderResponse toResponse(Order order) {
        var items = orderService.getItems(order.getId()).stream().map(OrderItemResponse::from).toList();
        var history = orderService.getHistory(order.getId()).stream().map(OrderStatusHistoryResponse::from).toList();
        return OrderResponse.from(order, items, history);
    }
}
