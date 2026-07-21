package com.example.ecommerce.cart.service;

import com.example.ecommerce.cart.model.Cart;
import com.example.ecommerce.cart.model.CartItem;
import com.example.ecommerce.cart.model.CartStatus;
import com.example.ecommerce.cart.repo.CartItemRepository;
import com.example.ecommerce.cart.repo.CartRepository;

import com.example.ecommerce.catalog.model.Product;
import com.example.ecommerce.catalog.repo.ProductRepository;
import com.example.ecommerce.common.exception.BadRequestException;
import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.common.exception.ResourceNotFoundException;
import com.example.ecommerce.warehouse.repo.InventoryItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final InventoryItemRepository inventoryItemRepository;

    public CartService(CartRepository cartRepository, CartItemRepository cartItemRepository,
                        ProductRepository productRepository, InventoryItemRepository inventoryItemRepository) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.productRepository = productRepository;
        this.inventoryItemRepository = inventoryItemRepository;
    }

    @Transactional
    public Cart getOrCreateActiveCart(Long customerId) {
        return cartRepository.findByCustomerIdAndStatus(customerId, CartStatus.ACTIVE)
                .orElseGet(() -> cartRepository.save(Cart.builder().customerId(customerId).build()));
    }

    @Transactional(readOnly = true)
    public List<CartItem> getItems(Long cartId) {
        return cartItemRepository.findByCartId(cartId);
    }

    /**
     * Adds (or increments) an item in the customer's cart. This is a soft availability check
     * against current stock, not a reservation - the authoritative check happens atomically at
     * checkout, so stock can still legitimately run out between adding to cart and paying.
     */
    @Transactional
    public Cart addItem(Long customerId, Long productId, int quantity) {
        Cart cart = getOrCreateActiveCart(customerId);
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> ResourceNotFoundException.of("Product", productId));
        if (!product.isActive()) {
            throw new BadRequestException("Product is no longer available: " + productId);
        }

        CartItem item = cartItemRepository.findByCartIdAndProductId(cart.getId(), productId).orElse(null);
        int newQuantity = (item != null ? item.getQuantity() : 0) + quantity;

        int totalAvailable = inventoryItemRepository.totalAvailable(productId);
        if (newQuantity > totalAvailable) {
            throw new ConflictException("Only " + totalAvailable + " unit(s) of product " + productId + " are currently available");
        }

        if (item != null) {
            item.setQuantity(newQuantity);
        } else {
            item = CartItem.builder().cart(cart).product(product).quantity(newQuantity).build();
        }
        cartItemRepository.save(item);
        return cart;
    }

    @Transactional
    public Cart updateItemQuantity(Long customerId, Long productId, int quantity) {
        Cart cart = getOrCreateActiveCart(customerId);
        CartItem item = cartItemRepository.findByCartIdAndProductId(cart.getId(), productId)
                .orElseThrow(() -> ResourceNotFoundException.of("CartItem for product", productId));

        if (quantity == 0) {
            cartItemRepository.delete(item);
            return cart;
        }

        int totalAvailable = inventoryItemRepository.totalAvailable(productId);
        if (quantity > totalAvailable) {
            throw new ConflictException("Only " + totalAvailable + " unit(s) of product " + productId + " are currently available");
        }
        item.setQuantity(quantity);
        cartItemRepository.save(item);
        return cart;
    }

    @Transactional
    public void removeItem(Long customerId, Long productId) {
        Cart cart = getOrCreateActiveCart(customerId);
        cartItemRepository.findByCartIdAndProductId(cart.getId(), productId)
                .ifPresent(cartItemRepository::delete);
    }

    @Transactional
    public void clear(Long customerId) {
        Cart cart = getOrCreateActiveCart(customerId);
        cartItemRepository.deleteByCartId(cart.getId());
    }
}
