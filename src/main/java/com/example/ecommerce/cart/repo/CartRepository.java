package com.example.ecommerce.cart.repo;

import com.example.ecommerce.cart.model.Cart;
import com.example.ecommerce.cart.model.CartStatus;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CartRepository extends JpaRepository<Cart, Long> {

    Optional<Cart> findByCustomerIdAndStatus(Long customerId, CartStatus status);
}
