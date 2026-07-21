package com.example.ecommerce.order.controller;

import com.example.ecommerce.order.model.Order;
import com.example.ecommerce.order.repo.OrderRepository;
import com.example.ecommerce.order.service.OrderService;
import com.example.ecommerce.order.model.OrderStatus;
import com.example.ecommerce.order.dto.OrderItemResponse;
import com.example.ecommerce.order.dto.OrderResponse;
import com.example.ecommerce.order.dto.OrderStatusHistoryResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/orders")
public class AdminOrderController {

    private final OrderRepository orderRepository;
    private final OrderService orderService;

    public AdminOrderController(OrderRepository orderRepository, OrderService orderService) {
        this.orderRepository = orderRepository;
        this.orderService = orderService;
    }

    @GetMapping
    public Page<OrderResponse> list(@RequestParam(required = false) OrderStatus status, Pageable pageable) {
        Page<Order> orders = status != null ? orderRepository.findByStatus(status, pageable) : orderRepository.findAll(pageable);
        return orders.map(this::toResponse);
    }

    @GetMapping("/{id}")
    public OrderResponse get(@PathVariable Long id) {
        return toResponse(orderService.findById(id));
    }

    private OrderResponse toResponse(Order order) {
        var items = orderService.getItems(order.getId()).stream().map(OrderItemResponse::from).toList();
        var history = orderService.getHistory(order.getId()).stream().map(OrderStatusHistoryResponse::from).toList();
        return OrderResponse.from(order, items, history);
    }
}
